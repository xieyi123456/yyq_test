package com.webox.common;

import java.util.List;
import java.util.Map;

/** Business exception mapped to a proper HTTP status by GlobalExceptionHandler. */
public class ApiException extends RuntimeException {
    public final int status;
    public final Map<String, Object> extra;

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
        this.extra = Map.of();
    }

    public ApiException(int status, String message, Map<String, Object> extra) {
        super(message);
        this.status = status;
        this.extra = extra;
    }

    public static ApiException badRequest(String msg) { return new ApiException(400, msg); }
    public static ApiException unauthorized(String msg) { return new ApiException(401, msg); }
    public static ApiException forbidden(String msg) { return new ApiException(403, msg); }
    public static ApiException notFound(String msg) { return new ApiException(404, msg); }
    public static ApiException conflict(String msg, Map<String, Object> extra) { return new ApiException(409, msg, extra); }

    @SuppressWarnings("unchecked")
    public static ApiException conflict(String msg, List<Map<String, Object>> items) {
        return new ApiException(409, msg, Map.of("items", (List<Object>) (List<?>) items));
    }
}
