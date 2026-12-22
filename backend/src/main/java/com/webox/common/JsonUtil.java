package com.webox.common;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;

/** Small JSON helper for JSON-string columns (allergens, options, preferences). */
public class JsonUtil {
    private static final ObjectMapper M = new ObjectMapper();

    public static String write(Object o) {
        try { return M.writeValueAsString(o); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    public static <T> T read(String json, TypeReference<T> type) {
        try { return json == null || json.isBlank() ? null : M.readValue(json, type); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    public static List<String> readList(String json) {
        return json == null || json.isBlank() ? List.of() : read(json, new TypeReference<List<String>>() {});
    }
}
