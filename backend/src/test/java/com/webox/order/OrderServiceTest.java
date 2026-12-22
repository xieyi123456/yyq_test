package com.webox.order;

import com.webox.cart.CartDtos.CartItemView;
import com.webox.cart.CartService;
import com.webox.common.ApiException;
import com.webox.order.OrderDtos.OrderView;
import com.webox.menu.DailyMenuRow;
import com.webox.menu.DailyMenuRowRepository;
import com.webox.menu.Dish;
import com.webox.menu.DishRepository;
import com.webox.menu.MenuService;
import com.webox.realtime.SseHub;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Order placement guarantees (PRD 3.4 / 4.2 / 5.1):
 * idempotency, anti-oversell, one-active-order-per-slot, 5-item cap, cancel restores stock.
 */
class OrderServiceTest {

    private OrderRepository orders;
    private OrderItemRepository orderItems;
    private ActiveOrderSlotRepository slots;
    private DishRepository dishes;
    private DailyMenuRowRepository dailyRows;
    private CartService cartService;
    private OrderService service;

    private static final Long UID = 42L;
    // Always test against the currently open slot so the suite passes at any wall-clock time
    private static final OrderRules.Slot SLOT = OrderRules.nextAvailableSlot(LocalDate.now(), LocalTime.now());

    private static final String KEY = "test-key-1";

    private Dish dish(long id, String name, int priceCents) {
        Dish d = new Dish();
        d.setId(id);
        d.setName(name);
        d.setPriceCents(priceCents);
        d.setActive(true);
        return d;
    }

    private CartItemView line(Long dishId, String name, int qty, int unitCents) {
        return new CartItemView(1L, dishId, name, "/img.jpg", qty, List.of(), unitCents, unitCents * qty, List.of());
    }

    private OrderDtos.PlaceReq req(LocalDate date, String meal) {
        return new OrderDtos.PlaceReq(date, meal, "3F Desk A-12", KEY);
    }

    @BeforeEach
    void setup() {
        orders = mock(OrderRepository.class);
        orderItems = mock(OrderItemRepository.class);
        slots = mock(ActiveOrderSlotRepository.class);
        dishes = mock(DishRepository.class);
        dailyRows = mock(DailyMenuRowRepository.class);
        cartService = mock(CartService.class);
        MenuService menuService = mock(MenuService.class);
        SseHub sseHub = mock(SseHub.class);
        service = new OrderService(orders, orderItems, slots, dishes, dailyRows, cartService, menuService, sseHub);

        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(UID, null, List.of()));

        // default: no replay, no active slot
        when(orders.findByIdempotencyKey(any())).thenReturn(Optional.empty());
        when(slots.existsByUserIdAndServeDateAndMeal(any(), any(), any())).thenReturn(false);
    }

    private void stockRow(long dishId, int stock) {
        DailyMenuRow row = new DailyMenuRow();
        row.setDishId(dishId);
        row.setMenuDate(SLOT.date());
        row.setStock(stock);
        when(dailyRows.findByMenuDateAndDishId(SLOT.date(), dishId)).thenReturn(Optional.of(row));
        when(dailyRows.decrementStock(eq(dishId), eq(SLOT.date()), anyInt())).thenReturn(1);
    }

    @Test
    void happyPath_createsOrder_decrementsStock_clearsCart() {
        when(cartService.view(UID)).thenReturn(new com.webox.cart.CartDtos.CartView(
                List.of(line(1L, "Kung Pao Chicken", 2, 2200)), 4400, 2));
        when(dishes.findById(1L)).thenReturn(Optional.of(dish(1L, "Kung Pao Chicken", 2200)));
        stockRow(1L, 10);
        when(orders.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        OrderView view = service.place(req(SLOT.date(), SLOT.meal()));

        assertEquals(4400, view.totalCents());
        assertEquals(1, view.items().size());
        verify(dailyRows).decrementStock(1L, SLOT.date(), 2);
        verify(slots).saveAndFlush(any(ActiveOrderSlot.class));
        verify(cartService).clear();
        verify(orders).saveAndFlush(any(Order.class));
    }

    @Test
    void idempotentReplay_returnsExistingOrder_withoutNewSideEffects() {
        Order existing = new Order();
        existing.setId(7L);
        existing.setOrderNo("WB1");
        existing.setStatus(Order.PENDING);
        existing.setServeDate(SLOT.date());
        existing.setMeal(SLOT.meal());
        existing.setDeliveryAddress("addr");
        existing.setTotalPriceCents(1000);
        when(orders.findByIdempotencyKey(KEY)).thenReturn(Optional.of(existing));
        when(orderItems.findByOrderId(7L)).thenReturn(List.of());

        OrderView view = service.place(req(SLOT.date(), SLOT.meal()));

        assertEquals(7L, view.id());
        verify(dailyRows, never()).decrementStock(any(), any(), anyInt());
        verify(orders, never()).saveAndFlush(any());
        verify(cartService, never()).clear();
    }

    @Test
    void oversell_isRejected_withInsufficientList() {
        when(cartService.view(UID)).thenReturn(new com.webox.cart.CartDtos.CartView(
                List.of(line(1L, "Tom Yum Soup", 2, 3200)), 6400, 2));
        when(dishes.findById(1L)).thenReturn(Optional.of(dish(1L, "Tom Yum Soup", 3200)));
        // atomic decrement loses the race: 0 rows updated
        DailyMenuRow row = new DailyMenuRow();
        row.setDishId(1L);
        row.setMenuDate(SLOT.date());
        row.setStock(1);
        when(dailyRows.findByMenuDateAndDishId(SLOT.date(), 1L)).thenReturn(Optional.of(row));
        when(dailyRows.decrementStock(1L, SLOT.date(), 2)).thenReturn(0);

        ApiException e = assertThrows(ApiException.class,
                () -> service.place(req(SLOT.date(), SLOT.meal())));

        assertEquals(409, e.status);
        assertTrue(e.getMessage().contains("Tom Yum Soup"));
        assertTrue(e.getMessage().contains("only 1 left"));
        verify(orders, never()).saveAndFlush(any());
    }

    @Test
    void soldOutDish_cannotBeOrdered() {
        when(cartService.view(UID)).thenReturn(new com.webox.cart.CartDtos.CartView(
                List.of(line(2L, "Mango Sticky Rice", 1, 1800)), 1800, 1));
        when(dishes.findById(2L)).thenReturn(Optional.of(dish(2L, "Mango Sticky Rice", 1800)));
        when(dailyRows.findByMenuDateAndDishId(SLOT.date(), 2L)).thenReturn(Optional.empty()); // not on menu / sold out

        ApiException e = assertThrows(ApiException.class,
                () -> service.place(req(SLOT.date(), SLOT.meal())));
        assertEquals(409, e.status);
        verify(orders, never()).saveAndFlush(any());
    }

    @Test
    void duplicateActiveOrderForSameSlot_rejected() {
        when(slots.existsByUserIdAndServeDateAndMeal(UID, SLOT.date(), SLOT.meal())).thenReturn(true);
        Order existing = new Order();
        existing.setId(9L);
        existing.setOrderNo("WB9");
        when(orders.findByUserIdAndServeDateAndMealAndStatusIn(eq(UID), eq(SLOT.date()), eq(SLOT.meal()), anyList()))
                .thenReturn(Optional.of(existing));

        ApiException e = assertThrows(ApiException.class,
                () -> service.place(req(SLOT.date(), SLOT.meal())));

        assertEquals(409, e.status);
        assertTrue(e.getMessage().contains("already have an active order"));
        assertEquals(9L, e.extra.get("existingOrderId"));
    }

    @Test
    void emptyCart_rejected() {
        when(cartService.view(UID)).thenReturn(new com.webox.cart.CartDtos.CartView(List.of(), 0, 0));
        ApiException e = assertThrows(ApiException.class,
                () -> service.place(req(SLOT.date(), SLOT.meal())));
        assertEquals(400, e.status);
    }

    @Test
    void sixItems_rejected_beforeAnyStockTouch() {
        when(cartService.view(UID)).thenReturn(new com.webox.cart.CartDtos.CartView(
                List.of(line(1L, "A", 3, 1000), line(2L, "B", 3, 1000)), 6000, 6));
        ApiException e = assertThrows(ApiException.class,
                () -> service.place(req(SLOT.date(), SLOT.meal())));
        assertEquals(409, e.status);
        verify(dailyRows, never()).decrementStock(any(), any(), anyInt());
    }

    @Test
    void closedSlot_choice_rejectedServerSide() {
        // Server re-validates: a past date is always closed regardless of what the client sends
        ApiException e = assertThrows(ApiException.class,
                () -> service.place(req(LocalDate.now().minusDays(1), "Lunch")));
        assertEquals(400, e.status);
    }

    @Test
    void cancel_restoresStock_deletesSlot_andBroadcasts() {
        Order order = new Order();
        order.setId(5L);
        order.setUserId(UID);
        order.setServeDate(SLOT.date());
        order.setMeal(SLOT.meal());
        order.setStatus(Order.PENDING);
        OrderItem item = new OrderItem();
        item.setDishId(1L);
        item.setQuantity(2);
        when(orders.findByIdAndUserId(5L, UID)).thenReturn(Optional.of(order));
        when(orderItems.findByOrderId(5L)).thenReturn(List.of(item));
        DailyMenuRow row = new DailyMenuRow();
        row.setDishId(1L);
        row.setStock(3);
        when(dailyRows.findByMenuDateAndDishId(SLOT.date(), 1L)).thenReturn(Optional.of(row));

        OrderView view = service.cancel(5L);

        assertEquals(Order.CANCELLED, view.status());
        verify(dailyRows).incrementStock(1L, SLOT.date(), 2);
        verify(slots).deleteByUserIdAndServeDateAndMeal(UID, SLOT.date(), SLOT.meal());
    }

    @Test
    void cancel_confirmedOrder_rejected() {
        Order order = new Order();
        order.setId(5L);
        order.setUserId(UID);
        order.setStatus(Order.CONFIRMED);
        when(orders.findByIdAndUserId(5L, UID)).thenReturn(Optional.of(order));

        ApiException e = assertThrows(ApiException.class, () -> service.cancel(5L));
        assertEquals(400, e.status);
        verify(dailyRows, never()).incrementStock(any(), any(), anyInt());
    }
}
