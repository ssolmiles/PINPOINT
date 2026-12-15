package com.pinpoint.service;

import com.pinpoint.http.ApiException;

import java.net.URI;
import java.util.regex.Pattern;

/** Input validation shared by all modules. Messages match the wording in the original screens. */
public final class Validator {
    public static final String EMPTY_MESSAGE = "Please enter an input";
    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private Validator() { }

    public static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("EMPTY_FIELDS", EMPTY_MESSAGE, field);
        }
        return value.trim();
    }

    public static String email(String value) {
        String v = required(value, "email").toLowerCase();
        if (v.length() > 120 || !EMAIL.matcher(v).matches()) {
            throw ApiException.badRequest("INVALID_EMAIL", "Please enter a valid email address.", "email");
        }
        return v;
    }

    /** Registration rule from the proposal: 8–12 characters. */
    public static String password(String value, String field) {
        if (value == null || value.isEmpty()) throw ApiException.badRequest("EMPTY_FIELDS", EMPTY_MESSAGE, field);
        if (value.length() < 8 || value.length() > 12) {
            throw ApiException.badRequest("PASSWORD_LENGTH", "Use 8–12 characters.", field);
        }
        return value;
    }

    public static String maxLength(String value, int max, String field, String label) {
        if (value != null && value.length() > max) {
            throw ApiException.badRequest("TOO_LONG", label + " can be up to " + max + " characters.", field);
        }
        return value;
    }

    public static String minLength(String value, int min, String field, String label) {
        if (value == null || value.length() < min) {
            throw ApiException.badRequest("TOO_SHORT", label + " needs at least " + min + " characters.", field);
        }
        return value;
    }

    public static void coordinates(Double lat, Double lng) {
        if (lat == null || lng == null || lat.isNaN() || lng.isNaN()
                || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            throw ApiException.badRequest("LOCATION_REQUIRED",
                    "Choose the spot on the map or use your current location.", "location");
        }
    }

    /** Accepts only http(s) links with a real host, for the News Link feature. */
    public static String url(String value) {
        String v = required(value, "url");
        if (v.length() > 500) throw ApiException.badRequest("INVALID_URL", "That link is too long.", "url");
        try {
            URI uri = new URI(v);
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null || !uri.getHost().contains(".")) {
                throw new IllegalArgumentException();
            }
            return uri.toString();
        } catch (Exception e) {
            throw ApiException.badRequest("INVALID_URL", "Paste a full link that starts with https://", "url");
        }
    }

    /** Collapses whitespace runs and strips control characters from free text. */
    public static String cleanText(String value) {
        if (value == null) return null;
        StringBuilder sb = new StringBuilder();
        for (char c : value.toCharArray()) {
            if (c == '\n' || c == '\t' || c >= 0x20) sb.append(c == '\t' ? ' ' : c);
        }
        return sb.toString().replaceAll("[ ]{2,}", " ").replaceAll("\n{3,}", "\n\n").trim();
    }
}
