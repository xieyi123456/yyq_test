package com.webox.user;

import com.webox.auth.AuthController;
import com.webox.common.ApiException;
import com.webox.common.JsonUtil;
import com.webox.menu.MenuService;
import com.webox.user.PreferenceDtos.PrefReq;
import com.webox.user.PreferenceDtos.PrefRes;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import static com.webox.common.ApiException.badRequest;

@RestController
@RequestMapping("/api/preferences")
@RequiredArgsConstructor
public class PreferenceController {

    private final PreferenceRepository preferences;
    private final MenuService menuService;

    @GetMapping
    public PrefRes get() {
        Preference p = ensure();
        return new PrefRes(JsonUtil.readList(p.getAllergensJson()),
                JsonUtil.readList(p.getPreferredCategoriesJson()),
                p.getSpicePreference(), p.getTastePreference(),
                p.getBudgetMinCents(), p.getBudgetMaxCents(), p.isRecommendEnabled());
    }

    @PutMapping
    public PrefRes update(@Valid @RequestBody PrefReq req) {
        if (req.allergens() != null) {
            for (String a : req.allergens())
                if (!MenuService.ALLERGENS.contains(a)) throw badRequest("Unknown allergen: " + a);
        }
        if (req.preferredCategories() != null) {
            for (String c : req.preferredCategories())
                if (!MenuService.CATEGORIES.contains(c)) throw badRequest("Unknown category: " + c);
        }
        if (req.spicePreference() != null && !MenuService.SPICE_LEVELS.contains(req.spicePreference()))
            throw badRequest("Unknown spice level: " + req.spicePreference());
        if (req.tastePreference() != null && !MenuService.TASTES.contains(req.tastePreference()))
            throw badRequest("Unknown taste preference: " + req.tastePreference());
        if (req.budgetMinCents() != null && req.budgetMaxCents() != null && req.budgetMinCents() > req.budgetMaxCents())
            throw badRequest("Budget minimum cannot exceed budget maximum");

        Preference p = ensure();
        if (req.allergens() != null) p.setAllergensJson(JsonUtil.write(req.allergens()));
        if (req.preferredCategories() != null) p.setPreferredCategoriesJson(JsonUtil.write(req.preferredCategories()));
        if (req.spicePreference() != null) p.setSpicePreference(req.spicePreference());
        if (req.tastePreference() != null) p.setTastePreference(req.tastePreference());
        if (req.budgetMinCents() != null) p.setBudgetMinCents(req.budgetMinCents());
        if (req.budgetMaxCents() != null) p.setBudgetMaxCents(req.budgetMaxCents());
        if (req.recommendEnabled() != null) p.setRecommendEnabled(req.recommendEnabled());
        preferences.save(p);
        return get();
    }

    private Preference ensure() {
        Long uid = AuthController.currentUserId();
        Preference p = preferences.findById(uid).orElseGet(() -> {
            Preference np = new Preference();
            np.setUserId(uid);
            return preferences.save(np);
        });
        return p;
    }
}
