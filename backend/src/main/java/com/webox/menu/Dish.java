package com.webox.menu;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * A dish in the catalog. Prices are stored as integer cents to avoid float
 * precision issues (PRD 3.2 / 6). JSON columns: allergens, customization.
 */
@Entity
@Table(name = "dishes")
@Getter @Setter
public class Dish {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 500)
    private String description;

    /** Price in cents, e.g. 2250 = ¥22.50 */
    @Column(nullable = false)
    private int priceCents;

    /** Chinese / Western / Japanese / Light Meal / Korean / Southeast Asian */
    @Column(nullable = false, length = 40)
    private String category;

    /** Protein sources, e.g. "Chicken" or "Tofu, Pork" */
    @Column(length = 100)
    private String protein;

    /** JSON array of allergen enums */
    @Column(columnDefinition = "TEXT")
    private String allergensJson;

    /** None / Mild / Medium / Hot */
    @Column(nullable = false, length = 10)
    private String spiceLevel;

    /** JSON array of option groups: [{name, required, options:[{label, priceCents}]}] */
    @Column(columnDefinition = "TEXT")
    private String customizationJson;

    @Column(length = 300)
    private String imageUrl;

    /** On-shelf / off-shelf; off-shelf dishes are invisible to employees */
    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
