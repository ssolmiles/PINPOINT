package com.pinpoint.model;

/** Hazard categories covered by the study's scope (physical, non-emergency hazards), in the Drop Pin chip order. */
public enum Category {
    ROAD("Lubak"),
    DRAINAGE("Baha"),
    STREETLIGHT("Sirang poste"),
    OBSTRUCTION("Basura"),
    MANHOLE("Open manhole"),
    SIDEWALK("Sirang sidewalk");

    public final String label;

    Category(String label) { this.label = label; }

    public static Category parse(String value) {
        if (value == null) return null;
        for (Category c : values()) if (c.name().equalsIgnoreCase(value.trim())) return c;
        return null;
    }
}
