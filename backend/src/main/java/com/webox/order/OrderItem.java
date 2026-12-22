package com.webox.order;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Line item with price/name snapshots - later dish edits never rewrite history (PRD 3.4). */
@Entity
@Table(name = "order_items")
@Getter @Setter
public class OrderItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private Order order;

    @Column(name = "dish_id", nullable = false)
    private Long dishId;

    @Column(nullable = false, length = 120)
    private String dishName;

    /** Unit price in cents including option fees */
    @Column(nullable = false)
    private int unitPriceCents;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private int lineTotalCents;

    /** JSON array of selections, e.g. [{"group":"Bun","label":"Whole Wheat"}] */
    @Column(columnDefinition = "TEXT")
    private String optionsJson;
}
