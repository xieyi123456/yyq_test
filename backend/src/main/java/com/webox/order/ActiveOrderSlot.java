package com.webox.order;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Enforces "one active order per employee per day per meal" (PRD 4.2) at the
 * database level: a unique row per (user, date, meal) that is created in the
 * same transaction as the order and removed when the order is cancelled.
 * The unique index makes the rule race-proof even for concurrent submits.
 */
@Entity
@Table(name = "active_order_slots",
       uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "serve_date", "meal"}))
@Getter @Setter
public class ActiveOrderSlot {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "serve_date", nullable = false)
    private LocalDate serveDate;

    @Column(nullable = false, length = 10)
    private String meal;

    @Column(nullable = false)
    private Long orderId;
}
