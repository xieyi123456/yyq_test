package com.webox.console;

import com.webox.common.ApiException;
import com.webox.common.JsonUtil;
import com.webox.console.ConsoleDtos.*;
import com.webox.menu.*;
import com.webox.order.OrderRepository;
import com.webox.realtime.SseHub;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.*;

/** Console admin operations: dish CRUD, day-menu & stock setup, dashboard, image upload. */
@Service
@RequiredArgsConstructor
public class ConsoleService {

    private final DishRepository dishes;
    private final DailyMenuRowRepository dailyRows;
    private final OrderRepository orders;
    private final MenuService menuService;
    private final SseHub sseHub;
    private final org.springframework.core.env.Environment env;

    // ---------- dishes ----------

    @Transactional(readOnly = true)
    public DishPage listDishes(String q, String categories, int page, int size) {
        List<Dish> all = new ArrayList<>(dishes.findAll());
        if (q != null && !q.isBlank()) {
            String needle = q.trim().toLowerCase(Locale.ROOT);
            all.removeIf(d -> !d.getName().toLowerCase(Locale.ROOT).contains(needle)
                    && !d.getDescription().toLowerCase(Locale.ROOT).contains(needle));
        }
        if (categories != null && !categories.isBlank()) {
            List<String> cats = Arrays.stream(categories.split(",")).map(String::trim).toList();
            all.removeIf(d -> !cats.contains(d.getCategory()));
        }
        all.sort(Comparator.comparing(Dish::getId).reversed());
        int from = Math.max(0, page * size);
        List<DishAdminView> items = (from >= all.size() ? List.<Dish>of() : all.subList(from, Math.min(all.size(), from + size)))
                .stream().map(this::adminView).toList();
        return new DishPage(items, all.size(), page, size);
    }

    @Transactional
    public DishAdminView createDish(DishReq req) {
        Dish d = new Dish();
        apply(d, req);
        dishes.save(d);
        menuService.invalidateAll(); // catalog changed -> stale menus must not be served
        return adminView(d);
    }

    @Transactional
    public DishAdminView updateDish(Long id, DishReq req) {
        Dish d = dishes.findById(id).orElseThrow(() -> ApiException.notFound("Dish not found"));
        apply(d, req);
        dishes.save(d);
        menuService.invalidateAll();
        return adminView(d);
    }

    @Transactional
    public DishAdminView toggleActive(Long id, boolean active) {
        Dish d = dishes.findById(id).orElseThrow(() -> ApiException.notFound("Dish not found"));
        d.setActive(active);
        dishes.save(d);
        menuService.invalidateAll();
        return adminView(d);
    }

    private void apply(Dish d, DishReq req) {
        if (req.priceCents() == null || req.priceCents() < 0) throw ApiException.badRequest("Price must be >= 0");
        if (!MenuService.CATEGORIES.contains(req.category())) throw ApiException.badRequest("Unknown category: " + req.category());
        if (!MenuService.SPICE_LEVELS.contains(req.spiceLevel())) throw ApiException.badRequest("Unknown spice level: " + req.spiceLevel());
        if (req.allergens() != null) for (String a : req.allergens())
            if (!MenuService.ALLERGENS.contains(a)) throw ApiException.badRequest("Unknown allergen: " + a);
        d.setName(req.name().trim());
        d.setDescription(req.description().trim());
        d.setPriceCents(req.priceCents());
        d.setCategory(req.category());
        d.setProtein(req.protein() == null ? "None" : req.protein().trim());
        d.setAllergensJson(req.allergens() == null ? "[]" : JsonUtil.write(req.allergens()));
        d.setSpiceLevel(req.spiceLevel());
        d.setCustomizationJson(req.customization() == null ? null : JsonUtil.write(req.customization()));
        d.setImageUrl(req.imageUrl());
        d.setActive(req.active() == null || req.active());
    }

    private DishAdminView adminView(Dish d) {
        return new DishAdminView(d.getId(), d.getName(), d.getDescription(), d.getPriceCents(), d.getCategory(),
                d.getProtein(), JsonUtil.readList(d.getAllergensJson()), d.getSpiceLevel(),
                menuService.customization(d), d.getImageUrl(), d.isActive());
    }

    // ---------- day menu & stock (PRD 4.3; also used to set up TODAY for demos) ----------

    @Transactional(readOnly = true)
    public List<MenuRowView> dayMenu(LocalDate date) {
        Map<Long, DailyMenuRow> rows = new HashMap<>();
        for (DailyMenuRow r : dailyRows.findByMenuDate(date)) rows.put(r.getDishId(), r);
        List<MenuRowView> out = new ArrayList<>();
        for (Dish d : new ArrayList<>(dishes.findAll())) {
            if (!d.isActive()) continue;
            DailyMenuRow r = rows.get(d.getId());
            out.add(new MenuRowView(d.getId(), d.getName(), d.getCategory(), d.getPriceCents(),
                    d.getImageUrl(), r == null ? -1 : r.getStock())); // stock -1 = not on the menu
        }
        out.sort(Comparator.comparing(MenuRowView::name, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    @Transactional
    public List<MenuRowView> setDayMenu(LocalDate date, List<MenuRowReq> reqs) {
        for (MenuRowReq req : reqs) {
            if (!dishes.existsById(req.dishId())) throw ApiException.badRequest("Unknown dish: " + req.dishId());
            if (req.stock() < 0) throw ApiException.badRequest("Stock must be >= 0");
        }
        for (MenuRowReq req : reqs) {
            DailyMenuRow row = dailyRows.findByMenuDateAndDishId(date, req.dishId()).orElseGet(() -> {
                DailyMenuRow r = new DailyMenuRow();
                r.setMenuDate(date);
                r.setDishId(req.dishId());
                return r;
            });
            row.setStock(req.stock());
            dailyRows.save(row);
            sseHub.broadcast("stock", Map.of("date", date.toString(), "dishId", req.dishId(), "stock", req.stock()));
        }
        menuService.invalidate(date);
        return dayMenu(date);
    }

    // ---------- dashboard (PRD 5.3) ----------

    @Transactional(readOnly = true)
    public Dashboard dashboard(LocalDate today) {
        long pending = 0, confirmed = 0, completed = 0, cancelled = 0;
        for (Object[] row : orders.countByStatusByServeDate(today)) {
            String st = (String) row[0];
            long n = (Long) row[1];
            switch (st) {
                case "Pending" -> pending = n;
                case "Confirmed" -> confirmed = n;
                case "Completed" -> completed = n;
                case "Cancelled" -> cancelled = n;
            }
        }
        long lunch = 0, dinner = 0;
        for (Object[] row : orders.countByMealByServeDate(today)) {
            if ("Lunch".equals(row[0])) lunch = (Long) row[1];
            if ("Dinner".equals(row[0])) dinner = (Long) row[1];
        }
        List<TopDish> top = orders.topDishes(today.minusDays(6), today, PageRequest.of(0, 10)).stream()
                .map(r -> new TopDish((String) r[0], (Long) r[1])).toList();
        List<TrendPoint> trend = orders.dailyTrend(today.minusDays(6), today).stream()
                .map(r -> new TrendPoint(((LocalDate) r[0]).toString(),
                        ((Number) r[1]).longValue(), ((Number) r[2]).intValue())).toList();
        List<LowStock> low = dailyRows.findLowStock(today).stream().map(r -> {
            Dish d = dishes.findById(r.getDishId()).orElse(null);
            return new LowStock(r.getDishId(), d == null ? "?" : d.getName(), r.getStock());
        }).toList();
        return new Dashboard(orders.countByServeDate(today), orders.revenueByServeDate(today),
                pending, confirmed, completed, cancelled, lunch, dinner, top, trend, low);
    }

    // ---------- image upload ----------

    public String upload(Path uploadsDir, org.springframework.web.multipart.MultipartFile file) {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("Please select an image file");
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.')) : "";
        if (!List.of(".jpg", ".jpeg", ".png", ".webp").contains(ext))
            throw ApiException.badRequest("Only JPG / PNG / WebP images are supported");
        try {
            Files.createDirectories(uploadsDir);
            String filename = UUID.randomUUID() + ext;
            Files.copy(file.getInputStream(), uploadsDir.resolve(filename), StandardCopyOption.REPLACE_EXISTING);
            return "/uploads/" + filename;
        } catch (IOException e) {
            throw new ApiException(500, "Failed to save image");
        }
    }
}
