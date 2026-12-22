package com.webox.menu;

import com.webox.common.ApiException;
import com.webox.menu.MenuDtos.Opt;
import com.webox.menu.MenuDtos.OptGroup;
import com.webox.menu.MenuDtos.Sel;
import com.webox.user.PreferenceRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Customization validation & exact pricing in integer cents (PRD 3.2 / 6). */
class MenuServiceTest {

    private final MenuService svc = new MenuService(
            Mockito.mock(DishRepository.class),
            Mockito.mock(DailyMenuRowRepository.class),
            Mockito.mock(PreferenceRepository.class));

    private Dish burger() {
        Dish d = new Dish();
        d.setId(9L);
        d.setName("Classic Beef Burger");
        d.setPriceCents(3800);
        d.setCustomizationJson(com.webox.common.JsonUtil.write(List.of(
                new OptGroup("Bun", true, List.of(new Opt("Plain", 0), new Opt("Whole Wheat", 0))),
                new OptGroup("Add-ons", false, List.of(new Opt("Cheese", 300), new Opt("Bacon", 500))))));
        return d;
    }

    @Test
    void requiredGroupsMustBeSelected_evenWithNoExplicitOptions() {
        // The burger's Bun & Sauce groups are REQUIRED (PRD 3.2) - empty selection must be rejected
        ApiException e = assertThrows(ApiException.class, () -> svc.unitPriceCents(burger(), List.of()));
        assertEquals(400, e.status);
    }

    @Test
    void basePrice_dishWithoutRequiredGroups() {
        Dish caesar = new Dish();
        caesar.setId(2L);
        caesar.setName("Caesar Salad");
        caesar.setPriceCents(2850);
        caesar.setCustomizationJson(com.webox.common.JsonUtil.write(List.of(
                new OptGroup("Add-ons", false, List.of(new Opt("Bacon", 500))))));
        assertEquals(2850, svc.unitPriceCents(caesar, List.of()));
        assertEquals(3350, svc.unitPriceCents(caesar, List.of(new Sel("Add-ons", "Bacon"))));
    }

    @Test
    void optionFees_addedInCents_noFloatDrift() {
        int price = svc.unitPriceCents(burger(),
                List.of(new Sel("Bun", "Whole Wheat"), new Sel("Add-ons", "Cheese")));
        assertEquals(4100, price); // 38.00 + 3.00
    }

    @Test
    void requiredGroupMissing_rejected() {
        ApiException e = assertThrows(ApiException.class,
                () -> svc.unitPriceCents(burger(), List.of(new Sel("Add-ons", "Cheese"))));
        assertEquals(400, e.status);
        assertTrue(e.getMessage().contains("Bun"));
    }

    @Test
    void unknownOptionLabel_rejected() {
        assertThrows(ApiException.class,
                () -> svc.unitPriceCents(burger(), List.of(new Sel("Bun", "Garlic"))));
    }

    @Test
    void unknownOptionGroup_rejected() {
        assertThrows(ApiException.class,
                () -> svc.unitPriceCents(burger(), List.of(new Sel("Sauce", "Mayo"))));
    }

    @Test
    void integerCents_surviveLargeSums() {
        Dish d = burger();
        d.setPriceCents(2250);
        List<Sel> sels = List.of(new Sel("Bun", "Whole Wheat"), new Sel("Add-ons", "Bacon"));
        assertEquals(2750, svc.unitPriceCents(d, sels)); // 22.50 + 5.00
    }
}
