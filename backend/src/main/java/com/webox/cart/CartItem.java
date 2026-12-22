package com.webox.cart;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * A server-side cart line, so the cart follows the employee across phone and
 * desktop sessions (PRD 1). Same dish + same options = one line whose
 * quantity increases; different options = separate lines (PRD 3.3).
 */
@Entity
@Table(name = "cart_items")
@Getter @Setter
public class CartItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long dishId;

    @Column(nullable = false)
    private int quantity;

    /** JSON array of selections: [{"group":"Bun","label":"Whole Wheat"}] */
    @Column(columnDefinition = "TEXT")
    private String optionsJson;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
