package com.pinpoint.service;

import com.pinpoint.http.ApiException;

import java.util.List;
import java.util.Locale;

/**
 * The barangays of San Pedro, Laguna. Addresses and report locations are saved as
 * "street, Brgy. X", so every screen reads the same barangay from them.
 */
public final class Places {
    public static final List<String> BARANGAYS = List.of(
            "Bagong Silang", "Calendola", "Chrysanthemum", "Cuyab", "Estrella", "Fatima", "G.S.I.S.", "Landayan",
            "Langgam", "Laram", "Magsaysay", "Maharlika", "Narra", "Nueva", "Pacita 1", "Pacita 2", "Poblacion",
            "Riverside", "Rosario", "Sampaguita Village", "San Antonio", "San Lorenzo Ruiz", "San Roque",
            "San Vicente", "Santo Niño", "United Bayanihan", "United Better Living");

    private Places() { }

    /**
     * The barangay named in a free-text address or location, or null. Locations are saved as "street, Brgy. X", so
     * the text after the last "Brgy." is read first: "Magsaysay St, Brgy. Pacita 1" is Pacita 1, not Magsaysay.
     * Longest names win ("Pacita 1" before "Pacita").
     */
    public static String barangayOf(String text) {
        if (text == null) return null;
        String lower = text.toLowerCase(Locale.ROOT);
        int at = Math.max(lower.lastIndexOf("brgy."), lower.lastIndexOf("barangay "));
        if (at >= 0) {
            String named = longestIn(lower.substring(at));
            if (named != null) return named;
        }
        return longestIn(lower);
    }

    private static String longestIn(String hay) {
        String best = null;
        for (String b : BARANGAYS) {
            if (hay.contains(b.toLowerCase(Locale.ROOT)) && (best == null || b.length() > best.length())) best = b;
        }
        return best;
    }

    /** The barangay exactly as listed, or a field error. */
    public static String requireBarangay(String value) {
        String v = value == null ? "" : value.trim();
        for (String b : BARANGAYS) if (b.equalsIgnoreCase(v)) return b;
        throw ApiException.badRequest("INVALID_BARANGAY", v.isEmpty() ? "Please choose your barangay." : "Choose a barangay from the list.", "barangay");
    }

    /** "Pacita Ave" + "Landayan" becomes "Pacita Ave, Brgy. Landayan". */
    public static String compose(String street, String barangay) {
        return street + ", Brgy. " + barangay;
    }

    /** The typed part of a saved location: the text before ", Brgy. …" (for pre-filling edit forms). */
    public static String streetOf(String text) {
        if (text == null) return "";
        int i = text.indexOf(", Brgy. ");
        if (i >= 0) return text.substring(0, i);
        return text.startsWith("Brgy. ") ? "" : text;
    }
}
