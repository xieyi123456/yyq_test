package com.webox.cart;

import com.webox.menu.MenuDtos.Sel;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public class CartDtos {

    public record AddReq(@NotNull Long dishId,
                         @Size(max = 10, message = "Too many option groups") List<Sel> options,
                         /** false/absent -> server may return an allergen confirmation instead of adding */
                         boolean confirm) {}

    public record UpdateQtyReq(@Min(1) @Max(5) Integer quantity) {}

    public record CartItemView(Long id, Long dishId, String name, String imageUrl, int quantity,
                               List<Sel> options, int unitPriceCents, int lineTotalCents,
                               List<String> allergens) {}

    public record CartView(List<CartItemView> items, int totalCents, int totalQuantity) {}

    /** Returned instead of adding when the dish hits a flagged allergen (PRD 4.1). */
    public record AllergenConfirm(boolean requireConfirm, List<String> allergens) {}
}
