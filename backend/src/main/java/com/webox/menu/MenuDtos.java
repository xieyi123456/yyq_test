package com.webox.menu;

import java.util.List;

public class MenuDtos {

    /** One selectable option inside a customization group, price in cents. */
    public record Opt(String label, int priceCents) {}

    /** A customization group, e.g. Bun (required) / Add-ons (optional). */
    public record OptGroup(String name, boolean required, List<Opt> options) {}

    /** A selected option sent by the client: {"group":"Bun","label":"Whole Wheat"} */
    public record Sel(String group, String label) {}

    public record MenuDish(Long id, String name, String description, int priceCents, String category,
                           String protein, List<String> allergens, String spiceLevel,
                           List<OptGroup> customization, String imageUrl, boolean active,
                           Integer stock, boolean soldOut, boolean lowStock, int recommendScore) {}

    public record MenuPage(List<MenuDish> items, long total, int page, int size, String date) {}
}
