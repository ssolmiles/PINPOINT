package com.pinpoint.http;

/**
 * Thrown by services to return a clean error to the browser.
 * {@code code} is a stable machine-readable value (e.g. ACCOUNT_NOT_FOUND) the UI switches on;
 * {@code field} names the form field to highlight, if any.
 */
public class ApiException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    public final int status;
    public final String code;
    public final String field;
    /** Extra data for the browser, e.g. the matching reports for POSSIBLE_DUPLICATE. Optional. */
    public transient Object details;

    public ApiException(int status, String code, String message) {
        this(status, code, message, null);
    }

    public ApiException(int status, String code, String message, String field) {
        super(message);
        this.status = status;
        this.code = code;
        this.field = field;
    }

    public static ApiException badRequest(String code, String message, String field) {
        return new ApiException(400, code, message, field);
    }

    public static ApiException notFound(String message) {
        return new ApiException(404, "NOT_FOUND", message);
    }

    public ApiException withDetails(Object details) {
        this.details = details;
        return this;
    }

    public static ApiException conflict(String code, String message) {
        return new ApiException(409, code, message);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(403, "FORBIDDEN", message);
    }
}
