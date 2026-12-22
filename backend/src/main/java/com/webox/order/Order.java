package com.webox.order;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders", indexes = {
        @Index(name = "idx_orders_user", columnList = "user_id"),
        @Index(name = "idx_orders_serve", columnList = "serve_date,meal")
})
@Getter @Setter
public class Order {
    /** English status enum mandated by the PRD (3.4). */
    public static final String PENDING = "Pending";
    public static final String CONFIRMED = "Confirmed";
    public static final String COMPLETED = "Completed";
    public static final String CANCELLED = "Cancelled";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String orderNo;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "serve_date", nullable = false)
    private LocalDate serveDate;

    /** Lunch / Dinner */
    @Column(nullable = false, length = 10)
    private String meal;

    @Column(nullable = false, length = 20)
    private String status = PENDING;

    /** Total in cents, computed server-side from snapshots */
    @Column(nullable = false)
    private int totalPriceCents;

    @Column(nullable = false, length = 200)
    private String deliveryAddress;

    /**
     * Client-generated key for submit idempotency (PRD 3.4): repeated clicks /
     * network retries carrying the same key resolve to the same single order.
     */
    @Column(nullable = false, unique = true, length = 64)
    private String idempotencyKey;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();
}
