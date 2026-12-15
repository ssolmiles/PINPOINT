package com.pinpoint.model;

/** Community reactions on the Verified Reports Feed. */
public enum ReactionType {
    SEEN("I've seen this"),
    HELPFUL("Helpful"),
    URGENT("Urgent");

    public final String label;

    ReactionType(String label) { this.label = label; }

    public static ReactionType parse(String value) {
        if (value == null) return null;
        for (ReactionType t : values()) if (t.name().equalsIgnoreCase(value.trim())) return t;
        return null;
    }
}
