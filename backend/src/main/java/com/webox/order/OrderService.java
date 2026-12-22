package com.webox.order;

import com.fasterxml.jackson.core.type.TypeReference;
import com.webox.auth.AuthController;
import com.webox.cart.CartDtos.CartItemView;
import com.webox.cart.CartService;
import com.webox.common.ApiException;
import com.webox.common.JsonUtil;
import com.webox.menu.DailyMenuRow;
import com.webox.menu.DailyMenuRowRepository;
import com.webox.menu.Dish;
import com.webox.menu.DishRepository;
import com.webox.menu.MenuDtos.Sel;
import com.webox.menu.MenuService;
import com.webox.order.OrderDtos.ActiveRes;
import com.webox.order.OrderDtos.InsufficientItem;
import com.webox.order.OrderDtos.OrderItemView;
import com.webox.order.OrderDtos.OrderView;
import com.webox.order.OrderDtos.PlaceReq;
import com.webox.realtime.SseHub;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Order placement. Guarantees (all enforced inside one DB transaction):
 * - Idempotency: unique idempotency_key; a replayed submit returns the original order (PRD 3.4).
 * - No oversell: per-dish atomic conditional UPDATE ... WHERE stock >= qty (PRD 5.1).
 * - Cutoff rules: chosen slot re-validated server-side against 10:00 / 15:00 (PRD 4.2).
 * - One active order per day per meal: enforced by unique (user, date, meal) slot row (PRD 4.2).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private static final DateTimeFormatter ORDER_NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final ActiveOrderSlotRepository slots;
    private final DishRepository dishes;
    private final DailyMenuRowRepository dailyRows;
    private final CartService cartService;
    private final MenuService menuService;
    private final SseHub sseHub;

    @Transactional
    public OrderView place(PlaceReq req) {
        Long uid = AuthController.currentUserId();

        // 1) Idempotency fast-path: same submit intent -> same single order
        Optional<Order> replayed = orders.findByIdempotencyKey(req.idempotencyKey());
        if (replayed.isPresent()) return toView(replayed.get(), orderItems.findByOrderId(replayed.get().getId()));

        // 2) Server-side cutoff validation (client auto-switch is only a convenience)
        LocalDate today = LocalDate.now();
        OrderRules.Slot choice = new OrderRules.Slot(req.serveDate(), req.meal());
        OrderRules.validateChoice(choice, today, LocalTime.now());

        // 3) One active order per (user, date, meal)
        if (slots.existsByUserIdAndServeDateAndMeal(uid, choice.date(), choice.meal())) {
            Order existing = orders.findByUserIdAndServeDateAndMealAndStatusIn(
                    uid, choice.date(), choice.meal(), List.of(Order.PENDING, Order.CONFIRMED)).orElse(null);
            throw new ApiException(409,
                    "You already have an active order for this date and meal. Please view it instead.",
                    Map.of("existingOrderId", existing == null ? 0 : existing.getId(),
                           "existingOrderNo", existing == null ? "" : existing.getOrderNo()));
        }

        // 4) Cart snapshot & 5-item cap
        List<CartItemView> cartItems = cartService.view(uid).items();
        if (cartItems.isEmpty()) throw ApiException.badRequest("Your cart is empty");
        int totalQty = cartItems.stream().mapToInt(CartItemView::quantity).sum();
        if (totalQty > CartService.MAX_ITEMS_PER_ORDER)
            throw ApiException.conflict("Each order is limited to " + CartService.MAX_ITEMS_PER_ORDER +
                    " items in total", List.of());

        // 5) Atomic stock decrement per line; collect insufficiencies, rollback if any
        List<InsufficientItem> insufficient = new ArrayList<>();
        Map<Long, Integer> remainingByDish = new LinkedHashMap<>();
        for (CartItemView line : cartItems) {
            Dish dish = dishes.findById(line.dishId()).filter(Dish::isActive)
                    .orElseThrow(() -> ApiException.notFound("Dish no longer available: " + line.name()));
            DailyMenuRow row = dailyRows.findByMenuDateAndDishId(choice.date(), dish.getId()).orElse(null);
            if (row == null || dailyRows.decrementStock(dish.getId(), choice.date(), line.quantity()) == 0) {
                insufficient.add(new InsufficientItem(dish.getId(), dish.getName(), line.quantity(),
                        row == null ? 0 : row.getStock()));
            } else {
                remainingByDish.put(dish.getId(), row.getStock() - line.quantity());
            }
        }
        if (!insufficient.isEmpty()) {
            // Transaction rolls back: all earlier decrements are undone
            throw ApiException.conflict(
                    "Some dishes do not have enough stock: " +
                    insufficient.stream().map(i -> i.name() + " (only " + i.remaining() + " left)")
                            .reduce((a, b) -> a + ", " + b).orElse(""),
                    Map.of("insufficient", (Object) insufficient));
        }

        // 6) Build order with price snapshots
        Order order = new Order();
        order.setOrderNo("WB" + ORDER_NO_FMT.format(java.time.LocalDateTime.now()) +
                String.format("%04d", new Random().nextInt(10000)));
        order.setUserId(uid);
        order.setServeDate(choice.date());
        order.setMeal(choice.meal());
        order.setStatus(Order.PENDING);
        order.setDeliveryAddress(req.deliveryAddress().trim());
        order.setIdempotencyKey(req.idempotencyKey());
        int total = 0;
        for (CartItemView line : cartItems) {
            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setDishId(line.dishId());
            item.setDishName(line.name());
            item.setUnitPriceCents(line.unitPriceCents());
            item.setQuantity(line.quantity());
            item.setLineTotalCents(line.lineTotalCents());
            item.setOptionsJson(JsonUtil.write(line.options() == null ? List.of() : line.options()));
            order.getItems().add(item);
            total += line.lineTotalCents();
        }
        order.setTotalPriceCents(total);

        // 7) Persist order + unique active-slot row (race-proof duplicate guard)
        try {
            orders.saveAndFlush(order);
            ActiveOrderSlot slot = new ActiveOrderSlot();
            slot.setUserId(uid);
            slot.setServeDate(choice.date());
            slot.setMeal(choice.meal());
            slot.setOrderId(order.getId());
            slots.saveAndFlush(slot);
        } catch (DataIntegrityViolationException e) {
            // Concurrent duplicate (same key or same user+date+meal) -> single order wins, this one rolls back
            throw ApiException.conflict("Order already submitted. Please view your existing order.", Map.of());
        }

        cartService.clear();

        // 8) Drop the stale cached day menu (REST readers must not see old stock),
        //    then broadcast the new stock to all connected clients (PRD 5.1)
        menuService.invalidate(choice.date());
        remainingByDish.forEach((dishId, remaining) ->
                sseHub.broadcast("stock", Map.of("date", choice.date().toString(), "dishId", dishId, "stock", remaining)));

        log.info("Order placed: {} user={} date={} meal={} total={}", order.getOrderNo(), uid, choice.date(), choice.meal(), total);
        return toView(order, order.getItems());
    }

    @Transactional
    public OrderView cancel(Long orderId) {
        Long uid = AuthController.currentUserId();
        Order order = orders.findByIdAndUserId(orderId, uid)
                .orElseThrow(() -> ApiException.notFound("Order not found"));
        if (!Order.PENDING.equals(order.getStatus()))
            throw ApiException.badRequest("Only Pending orders can be cancelled");
        order.setStatus(Order.CANCELLED);
        menuService.invalidate(order.getServeDate());

        for (OrderItem item : orderItems.findByOrderId(orderId)) {
            dailyRows.incrementStock(item.getDishId(), order.getServeDate(), item.getQuantity());
            int remaining = dailyRows.findByMenuDateAndDishId(order.getServeDate(), item.getDishId())
                    .map(DailyMenuRow::getStock).orElse(0);
            sseHub.broadcast("stock", Map.of("date", order.getServeDate().toString(),
                    "dishId", item.getDishId(), "stock", remaining));
        }
        slots.deleteByUserIdAndServeDateAndMeal(uid, order.getServeDate(), order.getMeal());
        return toView(order, order.getItems());
    }

    @Transactional(readOnly = true)
    public List<OrderView> list(Long uid) {
        List<OrderView> out = new ArrayList<>();
        for (Order o : orders.findByUserIdOrderByCreatedAtDesc(uid))
            out.add(toView(o, orderItems.findByOrderId(o.getId())));
        return out;
    }

    @Transactional(readOnly = true)
    public OrderView detail(Long uid, Long orderId) {
        Order o = orders.findByIdAndUserId(orderId, uid).orElseThrow(() -> ApiException.notFound("Order not found"));
        return toView(o, orderItems.findByOrderId(orderId));
    }

    @Transactional(readOnly = true)
    public ActiveRes active(Long uid, LocalDate date, String meal) {
        return orders.findByUserIdAndServeDateAndMealAndStatusIn(uid, date, meal, List.of(Order.PENDING, Order.CONFIRMED))
                .map(o -> new ActiveRes(o.getId(), o.getStatus(), o.getOrderNo()))
                .orElse(null);
    }

    private OrderView toView(Order o, List<OrderItem> items) {
        List<OrderItemView> lines = items.stream().map(i -> new OrderItemView(i.getId(), i.getDishId(),
                i.getDishName(), JsonUtil.read(i.getOptionsJson(), new TypeReference<List<Sel>>() {}),
                i.getUnitPriceCents(), i.getQuantity(), i.getLineTotalCents())).toList();
        return new OrderView(o.getId(), o.getOrderNo(), o.getStatus(), o.getServeDate(), o.getMeal(),
                o.getDeliveryAddress(), o.getTotalPriceCents(), o.getCreatedAt().toString(), lines);
    }

    @SuppressWarnings("unused")
    private static final TypeReference<List<Sel>> SEL_LIST = new TypeReference<>() {};
}
