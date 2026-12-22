package com.webox.user;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Per-user dietary preferences (PRD 4.1). JSON columns hold string arrays. */
@Entity
@Table(name = "preferences")
@Getter @Setter
public class Preference {
    @Id
    private Long userId;

    /** JSON array of allergen enums: Peanuts/Dairy/Egg/Gluten/Soy/Fish/Shellfish */
    @Column(columnDefinition = "TEXT")
    private String allergensJson;

    /** JSON array of preferred categories, e.g. ["Chinese","Japanese"] */
    @Column(columnDefinition = "TEXT")
    private String preferredCategoriesJson;

    /** None / Mild / Medium / Hot */
    @Column(length = 20)
    private String spicePreference;

    /** Light / Medium / Heavy */
    @Column(length = 20)
    private String tastePreference;

    /** Per-meal budget range in cents (nullable) */
    private Integer budgetMinCents;
    private Integer budgetMaxCents;

    /** "Recommended for me" toggle persisted per user */
    @Column(nullable = false)
    private boolean recommendEnabled = false;
}
