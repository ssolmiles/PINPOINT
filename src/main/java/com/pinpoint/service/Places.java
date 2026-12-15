package com.pinpoint.service;

import java.util.List;
import java.util.Locale;

/** The barangays of San Pedro, Laguna: the pilot area's map filter and the "Kapitbahay · Barangay" display names. */
public final class Places {
    public static final List<String> BARANGAYS = List.of(
            "Bagong Silang", "Calendola", "Chrysanthemum", "Cuyab", "Estrella", "Fatima", "G.S.I.S.", "Landayan",
            "Langgam", "Laram", "Magsaysay", "Maharlika", "Narra", "Nueva", "Pacita 1", "Pacita 2", "Poblacion",
            "Riverside", "Rosario", "Sampaguita Village", "San Antonio", "San Lorenzo Ruiz", "San Roque",
            "San Vicente", "Santo Niño", "United Bayanihan", "United Better Living");

    private Places() { }

    /** The barangay named in a free-text address or location, or null. Longest names win ("Pacita 1" before "Pacita"). */
    public static String barangayOf(String text) {
        if (text == null) return null;
        String hay = text.toLowerCase(Locale.ROOT);
        String best = null;
        for (String b : BARANGAYS) {
            if (hay.contains(b.toLowerCase(Locale.ROOT)) && (best == null || b.length() > best.length())) best = b;
        }
        return best;
    }
}
