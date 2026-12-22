package com.webox.order;

import com.webox.common.ApiException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;

/**
 * Ordering time rules (PRD 4.2):
 * - Lunch must be ordered before 10:00, dinner before 15:00 (same day).
 * - When a slot is closed the system moves to the nearest still-open slot:
 *   today's dinner if before 15:00, otherwise tomorrow's lunch.
 */
public final class OrderRules {

    public static final String LUNCH = "Lunch";
    public static final String DINNER = "Dinner";

    public static final LocalTime LUNCH_CUTOFF = LocalTime.of(10, 0);
    public static final LocalTime DINNER_CUTOFF = LocalTime.of(15, 0);

    private OrderRules() {}

    public record Slot(LocalDate date, String meal) {}

    /** Nearest still-orderable slot at time `now`. */
    public static Slot nextAvailableSlot(LocalDate today, LocalTime now) {
        if (now.isBefore(LUNCH_CUTOFF)) return new Slot(today, LUNCH);
        if (now.isBefore(DINNER_CUTOFF)) return new Slot(today, DINNER);
        return new Slot(today.plusDays(1), LUNCH);
    }

    /** Validates an explicit date+meal choice against the cutoffs. */
    public static void validateChoice(Slot choice, LocalDate today, LocalTime now) {
        if (!choice.meal().equals(LUNCH) && !choice.meal().equals(DINNER))
            throw ApiException.badRequest("Meal must be Lunch or Dinner");
        if (choice.date().isBefore(today))
            throw ApiException.badRequest("Cannot order for a past date");
        if (choice.date().isAfter(today.plusDays(7)))
            throw ApiException.badRequest("Can only order up to 7 days ahead");
        if (choice.date().isEqual(today)) {
            if (choice.meal().equals(LUNCH) && !now.isBefore(LUNCH_CUTOFF))
                throw new ApiException(409, "Today's lunch ordering has closed. The nearest available slot is " +
                        suggest(now.isBefore(DINNER_CUTOFF) ? "today's dinner" : "tomorrow's lunch") + ".",
                        Map.of("suggestSlot", now.isBefore(DINNER_CUTOFF) ? DINNER : LUNCH,
                               "suggestDate", now.isBefore(DINNER_CUTOFF) ? today.toString() : today.plusDays(1).toString()));
            if (choice.meal().equals(DINNER) && !now.isBefore(DINNER_CUTOFF))
                throw new ApiException(409, "Today's dinner ordering has closed. The nearest available slot is tomorrow's lunch.",
                        Map.of("suggestSlot", LUNCH, "suggestDate", today.plusDays(1).toString()));
        }
    }

    private static String suggest(String s) { return s; }
}
