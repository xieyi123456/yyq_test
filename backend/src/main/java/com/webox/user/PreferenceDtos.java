package com.webox.user;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.List;

public class PreferenceDtos {

    public record PrefRes(List<String> allergens, List<String> preferredCategories, String spicePreference,
                          String tastePreference, Integer budgetMinCents, Integer budgetMaxCents,
                          boolean recommendEnabled) {}

    public record PrefReq(
            @Size(max = 7) List<String> allergens,
            @Size(max = 6) List<String> preferredCategories,
            String spicePreference,
            String tastePreference,
            @Min(0) @Max(1000000) Integer budgetMinCents,
            @Min(0) @Max(1000000) Integer budgetMaxCents,
            Boolean recommendEnabled) {}
}
