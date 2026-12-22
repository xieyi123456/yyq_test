package com.webox.order;

import com.webox.common.ApiException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

/** Cutoff & slot-switching rules (PRD 4.2). */
class OrderRulesTest {

    private static final LocalDate MON = LocalDate.of(2026, 3, 24);

    @Test
    void beforeLunchCutoff_nextSlotIsTodayLunch() {
        OrderRules.Slot s = OrderRules.nextAvailableSlot(MON, LocalTime.of(9, 30));
        assertEquals(MON, s.date());
        assertEquals("Lunch", s.meal());
    }

    @Test
    void afterLunchCutoff_switchesToTodayDinner() {
        // 10:30 lunch submit -> nearest still-open slot is TODAY's dinner (PRD example)
        OrderRules.Slot s = OrderRules.nextAvailableSlot(MON, LocalTime.of(10, 30));
        assertEquals(MON, s.date());
        assertEquals("Dinner", s.meal());
    }

    @Test
    void afterDinnerCutoff_switchesToTomorrowLunch() {
        OrderRules.Slot s = OrderRules.nextAvailableSlot(MON, LocalTime.of(15, 1));
        assertEquals(MON.plusDays(1), s.date());
        assertEquals("Lunch", s.meal());
    }

    @Test
    void exactCutoffMoments_areClosed() {
        assertEquals("Dinner", OrderRules.nextAvailableSlot(MON, OrderRules.LUNCH_CUTOFF).meal());
        assertEquals("Lunch", OrderRules.nextAvailableSlot(MON, OrderRules.DINNER_CUTOFF).meal());
        assertEquals(MON.plusDays(1), OrderRules.nextAvailableSlot(MON, OrderRules.DINNER_CUTOFF).date());
    }

    @Test
    void futureDate_bothMealsAllowed() {
        assertDoesNotThrow(() -> OrderRules.validateChoice(
                new OrderRules.Slot(MON.plusDays(2), "Lunch"), MON, LocalTime.of(11, 0)));
        assertDoesNotThrow(() -> OrderRules.validateChoice(
                new OrderRules.Slot(MON.plusDays(2), "Dinner"), MON, LocalTime.of(11, 0)));
    }

    @Test
    void todayLunchAfterCutoff_rejectedWithSuggestion() {
        ApiException e = assertThrows(ApiException.class, () -> OrderRules.validateChoice(
                new OrderRules.Slot(MON, "Lunch"), MON, LocalTime.of(10, 30)));
        assertEquals(409, e.status);
    }

    @Test
    void todayDinnerAfterCutoff_rejected() {
        ApiException e = assertThrows(ApiException.class, () -> OrderRules.validateChoice(
                new OrderRules.Slot(MON, "Dinner"), MON, LocalTime.of(15, 30)));
        assertEquals(409, e.status);
    }

    @Test
    void pastDate_rejected() {
        assertThrows(ApiException.class, () -> OrderRules.validateChoice(
                new OrderRules.Slot(MON.minusDays(1), "Lunch"), MON, LocalTime.of(9, 0)));
    }

    @Test
    void invalidMeal_rejected() {
        assertThrows(ApiException.class, () -> OrderRules.validateChoice(
                new OrderRules.Slot(MON, "Brunch"), MON, LocalTime.of(9, 0)));
    }

    @Test
    void todayLunchBeforeCutoff_accepted() {
        assertDoesNotThrow(() -> OrderRules.validateChoice(
                new OrderRules.Slot(MON, "Lunch"), MON, LocalTime.of(9, 59)));
    }
}
