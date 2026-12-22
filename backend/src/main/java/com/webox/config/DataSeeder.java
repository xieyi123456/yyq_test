package com.webox.config;

import com.webox.common.JsonUtil;
import com.webox.menu.DailyMenuRow;
import com.webox.menu.DailyMenuRowRepository;
import com.webox.menu.Dish;
import com.webox.menu.DishRepository;
import com.webox.menu.MenuDtos.Opt;
import com.webox.menu.MenuDtos.OptGroup;
import com.webox.order.*;
import com.webox.user.Preference;
import com.webox.user.PreferenceRepository;
import com.webox.user.User;
import com.webox.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Seeds demo data on first boot: admin + demo employees, the 9 PRD dishes plus
 * 41 more (50 total), TODAY's orderable menu with stock (incl. a low-stock and
 * a sold-out dish for the demo), and a week of history so the dashboard and AI
 * "avoid recent picks" have real data to work with (PRD 4.3 / 5.3).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final UserRepository users;
    private final PreferenceRepository prefs;
    private final DishRepository dishes;
    private final DailyMenuRowRepository dailyRows;
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final PasswordEncoder encoder;

    private record Seed(String name, String desc, int cents, String cat, String protein,
                        List<String> allergens, String spice, List<OptGroup> opts) {}

    @Override
    @Transactional
    public void run(String... args) {
        if (dishes.count() > 0) { log.info("Seed skipped: data already present"); return; }
        seedUsers();
        List<Dish> saved = seedDishes();
        seedTodayMenu(saved);
        seedHistory(saved);
        log.info("Seed complete: {} dishes", dishes.count());
    }

    private void seedUsers() {
        users.save(user("admin@webox.com", "Admin123", "ADMIN", "Canteen Admin"));
        User emma = users.save(user("emma@webox.com", "Password1", "USER", "Emma Wilson"));
        User leo = users.save(user("leo@webox.com", "Password1", "USER", "Leo Chen"));
        Preference pe = new Preference(); pe.setUserId(emma.getId()); prefs.save(pe);
        Preference pl = new Preference(); pl.setUserId(leo.getId());
        pl.setAllergensJson("[\"Peanuts\"]");
        pl.setPreferredCategoriesJson("[\"Japanese\",\"Light Meal\"]");
        pl.setSpicePreference("Mild");
        pl.setTastePreference("Light");
        pl.setBudgetMinCents(1500); pl.setBudgetMaxCents(3000);
        pl.setRecommendEnabled(true);
        prefs.save(pl);
    }

    private User user(String email, String pwd, String role, String name) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(pwd));
        u.setRole(role);
        u.setDisplayName(name);
        return u;
    }

    private List<Dish> seedDishes() {
        List<Seed> seeds = new ArrayList<>();
        // ----- the 9 PRD dishes (exact) -----
        seeds.add(new Seed("Kung Pao Chicken", "Classic Sichuan dish, chicken stir-fried with peanuts and dried chili", 2200, "Chinese", "Chicken", List.of("Peanuts"), "Medium", null));
        seeds.add(new Seed("Caesar Salad", "Fresh romaine lettuce with Parmesan and Caesar dressing", 2850, "Light Meal", "None", List.of("Dairy", "Egg"), "None",
                List.of(new OptGroup("Add-ons", false, List.of(new Opt("Grilled Chicken", 600), new Opt("Bacon", 500), new Opt("Avocado", 400))))));
        seeds.add(new Seed("Salmon Sashimi Set", "Fresh salmon sashimi with rice and miso soup", 4500, "Japanese", "Fish", List.of("Fish"), "None", null));
        seeds.add(new Seed("Tomato Pasta", "Classic Italian tomato pasta with fresh basil", 2650, "Western", "None", List.of("Gluten"), "None",
                List.of(new OptGroup("Pasta Type", true, List.of(new Opt("Spaghetti", 0), new Opt("Fusilli", 0), new Opt("Penne", 0))),
                        new OptGroup("Add-ons", false, List.of(new Opt("Bacon", 500), new Opt("Cheese", 300))))));
        seeds.add(new Seed("Tom Yum Soup", "Thai hot & sour shrimp soup with lemongrass, galangal, lime leaves", 3200, "Southeast Asian", "Shrimp", List.of("Shellfish"), "Hot", null));
        seeds.add(new Seed("Chicken Quinoa Bowl", "Low-fat high-protein grilled chicken with quinoa, avocado, veggies", 3580, "Light Meal", "Chicken", List.of(), "None",
                List.of(new OptGroup("Base", true, List.of(new Opt("Quinoa", 0), new Opt("Brown Rice", 0), new Opt("Mixed Grains", 0))))));
        seeds.add(new Seed("Mapo Tofu", "Sichuan classic, soft tofu with spicy minced meat", 1800, "Chinese", "Tofu, Pork", List.of("Soy"), "Medium", null));
        seeds.add(new Seed("Korean Bibimbap", "Stone-pot mixed rice with veggies, fried egg, and chili sauce", 3000, "Korean", "Egg", List.of("Egg", "Soy"), "Mild",
                List.of(new OptGroup("Add-ons", false, List.of(new Opt("Cheese", 300), new Opt("Fried Egg", 200), new Opt("Beef Slices", 800))))));
        seeds.add(new Seed("Classic Beef Burger", "Angus beef patty with lettuce, tomato, onion", 3800, "Western", "Beef", List.of("Gluten", "Dairy"), "None",
                List.of(new OptGroup("Bun", true, List.of(new Opt("Plain", 0), new Opt("Whole Wheat", 0))),
                        new OptGroup("Sauce", true, List.of(new Opt("Ketchup", 0), new Opt("Mustard", 0), new Opt("Mayo", 0), new Opt("BBQ", 0))),
                        new OptGroup("Add-ons", false, List.of(new Opt("Cheese", 300), new Opt("Bacon", 500), new Opt("Fried Egg", 200))))));
        // ----- 41 more dishes (catalog keeps growing, PRD 3.2) -----
        Object[][] more = {
            {"Sweet & Sour Pork", "Crispy pork tenderloin in tangy sweet and sour sauce", 2400, "Chinese", "Pork", new String[]{"Soy", "Gluten"}, "Mild"},
            {"Braised Beef Noodles", "Slow-braised beef over hand-pulled wheat noodles", 3200, "Chinese", "Beef", new String[]{"Gluten", "Soy"}, "None"},
            {"Steamed Fish with Ginger", "Whole steamed fish with ginger and scallion", 4200, "Chinese", "Fish", new String[]{"Fish"}, "None"},
            {"Di San Xian", "Stir-fried potato, eggplant and green pepper", 1900, "Chinese", "None", new String[]{"Soy"}, "None"},
            {"Chicken Congee", "Silky rice congee with shredded chicken", 1600, "Chinese", "Chicken", new String[]{}, "None"},
            {"Dan Dan Noodles", "Sichuan noodles with spicy minced pork sauce", 2100, "Chinese", "Pork", new String[]{"Peanuts", "Soy", "Gluten"}, "Hot"},
            {"Tea Egg & Rice Set", "Marinated tea egg with seasonal vegetables and rice", 1500, "Chinese", "Egg", new String[]{"Egg", "Soy"}, "None"},
            {"Xiaolongbao", "Steamed soup dumplings filled with pork", 2400, "Chinese", "Pork", new String[]{"Gluten", "Soy"}, "None"},
            {"Club Sandwich", "Triple-deck turkey club with crispy fries", 3200, "Western", "Turkey", new String[]{"Gluten", "Dairy"}, "None"},
            {"Grilled Salmon Steak", "Atlantic salmon with lemon butter and greens", 4800, "Western", "Fish", new String[]{"Fish", "Dairy"}, "None"},
            {"Mushroom Risotto", "Creamy arborio rice with porcini mushrooms", 3600, "Western", "None", new String[]{"Dairy"}, "None"},
            {"Beef Lasagna", "Layered pasta with rich beef ragu and cheese", 3800, "Western", "Beef", new String[]{"Gluten", "Dairy"}, "None"},
            {"Chicken Wrap", "Grilled chicken and veggies in a soft tortilla", 2600, "Western", "Chicken", new String[]{"Gluten"}, "None"},
            {"Pumpkin Soup", "Roasted pumpkin soup with a swirl of cream", 1800, "Western", "None", new String[]{"Dairy"}, "None"},
            {"BBQ Pulled Pork Burger", "Smoky pulled pork with coleslaw on a brioche bun", 4200, "Western", "Pork", new String[]{"Gluten"}, "None"},
            {"Chicken Katsu Curry", "Panko chicken cutlet with Japanese curry rice", 3400, "Japanese", "Chicken", new String[]{"Gluten", "Egg"}, "Mild"},
            {"Teriyaki Chicken Bento", "Grilled teriyaki chicken with rice and miso soup", 3600, "Japanese", "Chicken", new String[]{"Soy"}, "None"},
            {"Veggie Sushi Roll Set", "Cucumber, avocado and pickled radish rolls", 2800, "Japanese", "None", new String[]{"Soy"}, "None"},
            {"Miso Ramen", "Rich miso broth ramen with pork chashu", 3300, "Japanese", "Pork", new String[]{"Gluten", "Soy", "Egg"}, "None"},
            {"Unagi Don", "Grilled eel over rice with sweet unagi sauce", 5200, "Japanese", "Fish", new String[]{"Fish", "Soy"}, "None"},
            {"Tonkotsu Ramen", "Creamy pork broth ramen with wood ear mushroom", 3500, "Japanese", "Pork", new String[]{"Gluten", "Soy"}, "None"},
            {"Greek Salad", "Cucumber, tomato, olives and feta cheese", 2400, "Light Meal", "None", new String[]{"Dairy"}, "None"},
            {"Tuna Nicoise", "Tuna, green beans, egg and potato salad", 3200, "Light Meal", "Fish", new String[]{"Fish", "Egg"}, "None"},
            {"Avocado Toast", "Sourdough toast with smashed avocado and chili flakes", 2200, "Light Meal", "None", new String[]{"Gluten"}, "Mild"},
            {"Grilled Chicken Caesar Wrap", "Char-grilled chicken in a light caesar wrap", 2900, "Light Meal", "Chicken", new String[]{"Gluten", "Dairy", "Egg"}, "None"},
            {"Fruit & Yogurt Bowl", "Seasonal fruit with Greek yogurt and granola", 1900, "Light Meal", "None", new String[]{"Dairy", "Peanuts"}, "None"},
            {"Edamame & Quinoa Salad", "Protein-packed quinoa with edamame beans", 2500, "Light Meal", "Soybean", new String[]{"Soy"}, "None"},
            {"Clear Veggie Soup Set", "Light vegetable broth with whole-grain bread", 1700, "Light Meal", "None", new String[]{"Gluten"}, "None"},
            {"Korean Fried Chicken", "Crispy chicken in sweet-spicy gochujang glaze", 3800, "Korean", "Chicken", new String[]{"Gluten", "Soy"}, "Hot"},
            {"Kimchi Fried Rice", "Tangy kimchi fried rice with fried egg", 2200, "Korean", "Egg", new String[]{"Egg", "Soy"}, "Medium"},
            {"Bulgogi Beef Set", "Marinated grilled beef with rice and side dishes", 4200, "Korean", "Beef", new String[]{"Soy"}, "None"},
            {"Tteokbokki", "Rice cakes in spicy sweet gochujang sauce", 2000, "Korean", "None", new String[]{"Soy"}, "Hot"},
            {"Kimbap", "Seaweed rice rolls with pickled radish and beef", 2400, "Korean", "Beef", new String[]{"Soy", "Egg"}, "None"},
            {"Sundubu Jjigae", "Soft tofu stew in a bubbling stone pot", 3000, "Korean", "Tofu", new String[]{"Soy", "Shellfish"}, "Hot"},
            {"Pho Bo", "Vietnamese beef noodle soup with fresh herbs", 3000, "Southeast Asian", "Beef", new String[]{"Soy", "Fish"}, "None"},
            {"Hainanese Chicken Rice", "Poached chicken with fragrant rice and chili sauce", 2800, "Southeast Asian", "Chicken", new String[]{"Soy"}, "Mild"},
            {"Pad Thai", "Stir-fried rice noodles with shrimp and peanuts", 2900, "Southeast Asian", "Shrimp", new String[]{"Peanuts", "Fish", "Egg"}, "Medium"},
            {"Nasi Goreng", "Indonesian fried rice with a fried egg on top", 2500, "Southeast Asian", "Egg", new String[]{"Egg", "Soy", "Fish"}, "Medium"},
            {"Green Curry Chicken", "Thai green curry with bamboo shoots and rice", 3100, "Southeast Asian", "Chicken", new String[]{"Shellfish", "Fish"}, "Hot"},
            {"Laksa", "Spicy coconut noodle soup with prawns", 3300, "Southeast Asian", "Shrimp", new String[]{"Shellfish", "Fish", "Gluten"}, "Hot"},
            {"Mango Sticky Rice", "Sweet sticky rice with fresh mango and coconut milk", 1800, "Southeast Asian", "None", new String[]{}, "None"}
        };
        for (Object[] m : more)
            seeds.add(new Seed((String) m[0], (String) m[1], (Integer) m[2], (String) m[3], (String) m[4],
                    List.of((String[]) m[5]), (String) m[6], null));

        List<Dish> saved = new ArrayList<>();
        for (Seed s : seeds) {
            Dish d = new Dish();
            d.setName(s.name());
            d.setDescription(s.desc());
            d.setPriceCents(s.cents());
            d.setCategory(s.cat());
            d.setProtein(s.protein());
            d.setAllergensJson(JsonUtil.write(s.allergens()));
            d.setSpiceLevel(s.spice());
            d.setCustomizationJson(s.opts() == null ? null : JsonUtil.write(s.opts()));
            saved.add(d);
        }
        // Map the 20 provided product images cyclically (renamed to dish-01..20.jpg)
        for (int i = 0; i < saved.size(); i++)
            saved.get(i).setImageUrl(String.format("/images/dish-%02d.jpg", i % 20 + 1));
        dishes.saveAll(saved);
        return saved;
    }

    private void seedTodayMenu(List<Dish> saved) {
        LocalDate today = LocalDate.now();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        // One dish sold out, one low-stock, everything else well stocked (demo of PRD 5.1 UI states)
        String soldOutName = "Mango Sticky Rice";
        String lowStockName = "Tom Yum Soup";
        List<DailyMenuRow> rows = new ArrayList<>();
        for (Dish d : saved) {
            int stock = soldOutName.equals(d.getName()) ? 0
                    : lowStockName.equals(d.getName()) ? 3
                    : rnd.nextInt(12, 40);
            rows.add(row(today, d.getId(), stock));
        }
        // Tomorrow is also configured so "Set daily menu" (default next day) has data
        for (Dish d : saved) rows.add(row(today.plusDays(1), d.getId(), 30));
        dailyRows.saveAll(rows);
    }

    private DailyMenuRow row(LocalDate date, Long dishId, int stock) {
        DailyMenuRow r = new DailyMenuRow();
        r.setMenuDate(date);
        r.setDishId(dishId);
        r.setStock(stock);
        return r;
    }

    /** Past week of Completed orders (Leo) + a Confirmed order today -> dashboard & AI history have real data. */
    private void seedHistory(List<Dish> saved) {
        User leo = users.findByEmailIgnoreCase("leo@webox.com").orElseThrow();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        LocalDate today = LocalDate.now();
        long seq = 0;
        for (int daysAgo = 6; daysAgo >= 0; daysAgo--) {
            LocalDate serveDate = today.minusDays(daysAgo);
            int ordersPerDay = daysAgo == 0 ? 2 : rnd.nextInt(2, 5);
            for (int k = 0; k < ordersPerDay; k++) {
                String meal = k % 2 == 0 ? "Lunch" : "Dinner";
                Order o = new Order();
                o.setOrderNo("WBSEED" + String.format("%06d", ++seq));
                o.setUserId(leo.getId());
                o.setServeDate(serveDate);
                o.setMeal(meal);
                o.setStatus(daysAgo == 0 ? Order.CONFIRMED : Order.COMPLETED);
                o.setDeliveryAddress(List.of("3F Desk Area A-12", "5F Meeting Room Wing", "1F Reception Desk").get(rnd.nextInt(3)));
                o.setIdempotencyKey("seed-" + seq);
                o.setCreatedAt(Instant.now().minusSeconds((long) daysAgo * 86400L + rnd.nextInt(2, 6) * 3600L));
                int total = 0;
                for (int items = 0; items < rnd.nextInt(1, 3); items++) {
                    Dish d = saved.get(rnd.nextInt(saved.size()));
                    int qty = rnd.nextInt(1, 3);
                    OrderItem item = new OrderItem();
                    item.setOrder(o);
                    item.setDishId(d.getId());
                    item.setDishName(d.getName());
                    item.setUnitPriceCents(d.getPriceCents());
                    item.setQuantity(qty);
                    item.setLineTotalCents(d.getPriceCents() * qty);
                    item.setOptionsJson("[]");
                    o.getItems().add(item);
                    total += item.getLineTotalCents();
                }
                o.setTotalPriceCents(total);
                orders.save(o);
            }
        }
    }
}
