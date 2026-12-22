package com.webox.console;

import com.webox.menu.MenuDtos.OptGroup;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public class ConsoleDtos {

    public record DishReq(@NotBlank @Size(max = 120) String name,
                          @NotBlank @Size(max = 500) String description,
                          @NotNull Integer priceCents,
                          @NotBlank @Size(max = 40) String category,
                          @Size(max = 100) String protein,
                          List<String> allergens,
                          @NotBlank String spiceLevel,
                          List<OptGroup> customization,
                          @Size(max = 300) String imageUrl,
                          Boolean active) {}

    public record DishAdminView(Long id, String name, String description, int priceCents, String category,
                                String protein, List<String> allergens, String spiceLevel,
                                List<OptGroup> customization, String imageUrl, boolean active) {}

    public record DishPage(List<DishAdminView> items, long total, int page, int size) {}

    public record MenuRowReq(@NotNull Long dishId, @NotNull Integer stock) {}

    public record MenuRowView(Long dishId, String name, String category, int priceCents,
                              String imageUrl, int stock) {}

    public record LowStock(Long dishId, String name, int stock) {}

    public record Dashboard(long todayOrders, int todayRevenueCents,
                            long pending, long confirmed, long completed, long cancelled,
                            long lunchOrders, long dinnerOrders,
                            List<TopDish> topDishes, List<TrendPoint> trend, List<LowStock> lowStock) {}

    public record TopDish(String name, long quantity) {}

    public record TrendPoint(String date, long orders, int revenueCents) {}
}
