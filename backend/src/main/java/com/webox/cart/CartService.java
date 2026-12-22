package com.webox.cart;

import com.webox.auth.AuthController;
import com.webox.cart.CartDtos.AddReq;
import com.webox.cart.CartDtos.AllergenConfirm;
import com.webox.cart.CartDtos.CartItemView;
import com.webox.cart.CartDtos.CartView;
import com.webox.common.ApiException;
import com.webox.common.JsonUtil;
import com.webox.menu.DailyMenuRow;
import com.webox.menu.DailyMenuRowRepository;
import com.webox.menu.Dish;
import com.webox.menu.DishRepository;
import com.webox.menu.MenuDtos.Sel;
import com.webox.menu.MenuService;
import com.webox.user.Preference;
import com.webox.user.PreferenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CartService {

    public static final int MAX_ITEMS_PER_ORDER = 5;

    private final CartRepository cart;
    private final DishRepository dishes;
    private final DailyMenuRowRepository dailyRows;
    private final MenuService menuService;
    private final PreferenceRepository preferences;

    @Transactional
    public Object add(AddReq req) {
        Long uid = AuthController.currentUserId();
        Dish dish = dishes.findById(req.dishId()).filter(Dish::isActive)
                .orElseThrow(() -> ApiException.notFound("Dish not found"));

        List<Sel> options = req.options() == null ? List.of() : req.options();
        // Validates required groups & unknown options, and computes exact unit price in cents
        int unitPrice = menuService.unitPriceCents(dish, options);

        // Sold-out check against today's menu stock (PRD 5.1)
        DailyMenuRow row = dailyRows.findByMenuDateAndDishId(LocalDate.now(), dish.getId()).orElse(null);
        if (row != null && row.getStock() <= 0)
            throw ApiException.conflict("This dish is sold out for today", List.of());

        // Allergen reminder (PRD 4.1): warn, never silently filter
        if (!req.confirm()) {
            Preference p = preferences.findById(uid).orElse(null);
            List<String> flagged = p == null ? List.of() : JsonUtil.readList(p.getAllergensJson());
            List<String> hit = JsonUtil.readList(dish.getAllergensJson()).stream()
                    .filter(flagged::contains).toList();
            if (!hit.isEmpty()) return new AllergenConfirm(true, hit);
        }

        // Per-order quantity cap: 5 items in total (PRD 4.2)
        int current = totalQuantity(uid);
        if (current + 1 > MAX_ITEMS_PER_ORDER)
            throw ApiException.conflict("Each order is limited to " + MAX_ITEMS_PER_ORDER + " items in total", List.of());

        String optionsJson = JsonUtil.write(options);
        CartItem item = cart.findByUserIdAndDishIdAndOptionsJson(uid, dish.getId(), optionsJson)
                .orElseGet(() -> {
                    CartItem c = new CartItem();
                    c.setUserId(uid);
                    c.setDishId(dish.getId());
                    c.setOptionsJson(optionsJson);
                    c.setQuantity(0);
                    return c;
                });
        item.setQuantity(item.getQuantity() + 1);
        cart.save(item);
        return view(uid);
    }

    @Transactional
    public CartView updateQuantity(Long itemId, int quantity) {
        Long uid = AuthController.currentUserId();
        CartItem item = owned(uid, itemId);
        int others = totalQuantity(uid) - item.getQuantity();
        if (others + quantity > MAX_ITEMS_PER_ORDER)
            throw ApiException.conflict("Each order is limited to " + MAX_ITEMS_PER_ORDER + " items in total", List.of());
        if (quantity <= 0) cart.delete(item);
        else { item.setQuantity(quantity); cart.save(item); }
        return view(uid);
    }

    @Transactional
    public CartView remove(Long itemId) {
        Long uid = AuthController.currentUserId();
        cart.delete(owned(uid, itemId));
        return view(uid);
    }

    @Transactional
    public CartView clear() {
        Long uid = AuthController.currentUserId();
        cart.deleteByUserId(uid);
        return view(uid);
    }

    @Transactional(readOnly = true)
    public CartView view(Long uid) {
        List<CartItemView> items = new ArrayList<>();
        int totalCents = 0, totalQty = 0;
        for (CartItem c : cart.findByUserIdOrderByCreatedAtAsc(uid)) {
            Dish d = dishes.findById(c.getDishId()).orElse(null);
            if (d == null) continue;
            List<Sel> options = JsonUtil.read(c.getOptionsJson(),
                    new com.fasterxml.jackson.core.type.TypeReference<List<Sel>>() {});
            int unit = menuService.unitPriceCents(d, options);
            int line = unit * c.getQuantity();
            totalCents += line;
            totalQty += c.getQuantity();
            items.add(new CartItemView(c.getId(), d.getId(), d.getName(), d.getImageUrl(), c.getQuantity(),
                    options, unit, line, JsonUtil.readList(d.getAllergensJson())));
        }
        return new CartView(items, totalCents, totalQty);
    }

    @Transactional(readOnly = true)
    public int totalQuantity(Long uid) {
        return cart.findByUserIdOrderByCreatedAtAsc(uid).stream().mapToInt(CartItem::getQuantity).sum();
    }

    private CartItem owned(Long uid, Long itemId) {
        CartItem item = cart.findById(itemId).orElseThrow(() -> ApiException.notFound("Cart item not found"));
        if (!item.getUserId().equals(uid)) throw ApiException.forbidden("Not your cart item");
        return item;
    }
}
