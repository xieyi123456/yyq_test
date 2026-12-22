package com.webox.menu;

import com.webox.common.ApiException;
import com.webox.common.JsonUtil;
import com.webox.menu.MenuDtos.MenuDish;
import com.webox.menu.MenuDtos.Opt;
import com.webox.menu.MenuDtos.OptGroup;
import com.webox.menu.MenuDtos.Sel;
import com.webox.user.Preference;
import com.webox.user.PreferenceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Menu read path. The day menu (dish + remaining stock) is a hot dataset during
 * the 9:30-10:00 ordering peak (PRD 1 / 3.2), so reads are served from an
 * in-process cache with a short TTL, invalidated eagerly whenever the console
 * changes a dish or the day menu. This keeps the read load off MySQL while
 * bounding staleness to 60s even without explicit invalidation.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MenuService {

    public static final List<String> CATEGORIES =
            List.of("Chinese", "Western", "Japanese", "Light Meal", "Korean", "Southeast Asian");
    public static final List<String> ALLERGENS =
            List.of("Peanuts", "Dairy", "Egg", "Gluten", "Soy", "Fish", "Shellfish");
    public static final List<String> SPICE_LEVELS = List.of("None", "Mild", "Medium", "Hot");
    public static final List<String> TASTES = List.of("Light", "Medium", "Heavy");

    private static final Duration TTL = Duration.ofSeconds(60);

    private final DishRepository dishes;
    private final DailyMenuRowRepository dailyRows;
    private final PreferenceRepository preferences;

    private final Map<LocalDate, CacheEntry> cache = new ConcurrentHashMap<>();

    private record CacheEntry(List<MenuDish> items, Instant at) {}

    // ---------- read path ----------

    public List<MenuDish> dayMenu(LocalDate date) {
        CacheEntry e = cache.get(date);
        if (e != null && Duration.between(e.at, Instant.now()).compareTo(TTL) < 0) return e.items();
        List<MenuDish> items = loadDayMenu(date);
        cache.put(date, new CacheEntry(items, Instant.now()));
        return items;
    }

    private List<MenuDish> loadDayMenu(LocalDate date) {
        Map<Long, Integer> stock = new HashMap<>();
        for (DailyMenuRow r : dailyRows.findByMenuDate(date)) stock.put(r.getDishId(), r.getStock());
        List<MenuDish> out = new ArrayList<>();
        for (Dish d : dishes.findByActiveTrue()) {
            if (!stock.containsKey(d.getId())) continue; // not on today's menu
            out.add(toDto(d, stock.get(d.getId()), 0));
        }
        out.sort(Comparator.comparing(MenuDish::id));
        return out;
    }

    public MenuDish toDto(Dish d, Integer stock, int recommendScore) {
        boolean soldOut = stock != null && stock <= 0;
        return new MenuDish(d.getId(), d.getName(), d.getDescription(), d.getPriceCents(), d.getCategory(),
                d.getProtein(), JsonUtil.readList(d.getAllergensJson()), d.getSpiceLevel(),
                customization(d), d.getImageUrl(), d.isActive(), stock, soldOut,
                stock != null && stock > 0 && stock <= 3, recommendScore);
    }

    @SuppressWarnings("unchecked")
    public List<OptGroup> customization(Dish d) {
        if (d.getCustomizationJson() == null || d.getCustomizationJson().isBlank()) return List.of();
        return JsonUtil.read(d.getCustomizationJson(), new TypeRefList());
    }

    private static final class TypeRefList extends com.fasterxml.jackson.core.type.TypeReference<List<OptGroup>> {}

    public void invalidate(LocalDate date) { cache.remove(date); }
    public void invalidateAll() { cache.clear(); }

    // ---------- preference-based ordering (PRD 4.1 "Recommended for me") ----------

    public List<MenuDish> sortedByPreference(List<MenuDish> items, Long userId) {
        Preference p = preferences.findById(userId).orElse(null);
        if (p == null || !p.isRecommendEnabled()) return items;
        List<String> cats = JsonUtil.readList(p.getPreferredCategoriesJson());
        int min = p.getBudgetMinCents() == null ? 0 : p.getBudgetMinCents();
        int max = p.getBudgetMaxCents() == null ? Integer.MAX_VALUE : p.getBudgetMaxCents();
        List<MenuDish> scored = new ArrayList<>();
        for (MenuDish m : items) {
            int score = 0;
            if (cats.contains(m.category())) score += 2;
            if (p.getSpicePreference() != null && p.getSpicePreference().equals(m.spiceLevel())) score += 1;
            if (m.priceCents() >= min && m.priceCents() <= max) score += 1;
            scored.add(new MenuDish(m.id(), m.name(), m.description(), m.priceCents(), m.category(),
                    m.protein(), m.allergens(), m.spiceLevel(), m.customization(), m.imageUrl(),
                    m.active(), m.stock(), m.soldOut(), m.lowStock(), score));
        }
        scored.sort(Comparator.comparingInt(MenuDish::recommendScore).reversed());
        return scored;
    }

    // ---------- pricing (shared by cart & order; integer cents, no floats) ----------

    /**
     * Unit price in cents = dish price + selected options' extra fees.
     * Validates that every selected option exists and every required group is satisfied.
     */
    public int unitPriceCents(Dish dish, List<Sel> selections) {
        List<OptGroup> groups = customization(dish);
        Map<String, String> chosen = new HashMap<>();
        if (selections != null) {
            for (Sel s : selections) {
                if (s.group() == null || s.label() == null) throw ApiException.badRequest("Invalid option selection");
                chosen.put(s.group(), s.label());
            }
        }
        int total = dish.getPriceCents();
        for (OptGroup g : groups) {
            String label = chosen.get(g.name());
            if (label == null) {
                if (g.required())
                    throw ApiException.badRequest("Please choose a \"" + g.name() + "\" option for " + dish.getName());
                continue;
            }
            Opt opt = g.options().stream().filter(o -> o.label().equals(label)).findFirst()
                    .orElseThrow(() -> ApiException.badRequest("Invalid option \"" + label + "\" for " + g.name()));
            total += opt.priceCents();
            chosen.remove(g.name());
        }
        if (!chosen.isEmpty())
            throw ApiException.badRequest("Unknown option group \"" + chosen.keySet().iterator().next() + "\"");
        return total;
    }
}
