package com.webox.menu;

import com.webox.auth.AuthController;
import com.webox.common.ApiException;
import com.webox.menu.MenuDtos.MenuDish;
import com.webox.menu.MenuDtos.MenuPage;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Employee-facing menu API. Reads go through the cached day menu; filtering,
 * multi-select categories, search and pagination are applied in memory so the
 * peak-hour read path never hits MySQL directly (PRD 3.2 / A.2 caching).
 */
@RestController
@RequestMapping("/api/menu")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;
    private final DishRepository dishes;

    @GetMapping
    public MenuPage menu(@RequestParam(required = false) String date,
                         @RequestParam(required = false) String q,
                         @RequestParam(required = false) String categories,
                         @RequestParam(required = false, defaultValue = "false") boolean recommended,
                         @RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "12") int size) {
        LocalDate d = parseDate(date);
        List<MenuDish> items = menuService.dayMenu(d);
        if (recommended) items = menuService.sortedByPreference(items, AuthController.currentUserId());
        if (q != null && !q.isBlank()) {
            String needle = q.trim().toLowerCase(Locale.ROOT);
            items = items.stream().filter(m ->
                    m.name().toLowerCase().contains(needle) ||
                    m.description().toLowerCase().contains(needle)).toList();
        }
        if (categories != null && !categories.isBlank()) {
            List<String> cats = Arrays.stream(categories.split(",")).map(String::trim).toList();
            items = items.stream().filter(m -> cats.contains(m.category())).toList();
        }
        int total = items.size();
        int from = Math.max(0, page * size);
        if (from > total) items = List.of();
        else items = items.subList(from, Math.min(total, from + size));
        return new MenuPage(items, total, page, size, d.toString());
    }

    @GetMapping("/dishes/{id}")
    public MenuDish dish(@PathVariable Long id, @RequestParam(required = false) String date) {
        LocalDate d = parseDate(date);
        return menuService.dayMenu(d).stream().filter(m -> m.id().equals(id)).findFirst()
                .orElseGet(() -> menuService.toDto(
                        dishes.findById(id).orElseThrow(() -> ApiException.notFound("Dish not found")), null, 0));
    }

    static LocalDate parseDate(String date) {
        if (date == null || date.isBlank()) return LocalDate.now();
        try { return LocalDate.parse(date); }
        catch (Exception e) { throw ApiException.badRequest("Invalid date, expected YYYY-MM-DD"); }
    }
}
