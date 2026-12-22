package com.webox.menu;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/** One row of a day's menu: which dish is offered and how much stock remains (PRD 4.3 / 5.1). */
@Entity
@Table(name = "daily_menu_rows",
       uniqueConstraints = @UniqueConstraint(columnNames = {"menu_date", "dish_id"}))
@Getter @Setter
public class DailyMenuRow {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "menu_date", nullable = false)
    private LocalDate menuDate;

    @Column(name = "dish_id", nullable = false)
    private Long dishId;

    /** Remaining servings for that day; decremented atomically on order (no oversell). */
    @Column(nullable = false)
    private int stock;
}
