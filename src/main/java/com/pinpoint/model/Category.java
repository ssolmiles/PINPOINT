package com.pinpoint.model;

/**
 * Hazard types in the Drop Pin chip order. The study's scope is physical, non-emergency hazards;
 * OTHER covers any hazard not on the list, with the resident's own description as the report title.
 */
public enum Category {
    ROAD("Pothole", "Lubak"),
    DRAINAGE("Flooding", "Baha"),
    STREETLIGHT("Broken streetlight", "Sirang poste ng ilaw"),
    OBSTRUCTION("Garbage", "Basura"),
    MANHOLE("Open manhole", "Bukas na manhole"),
    SIDEWALK("Broken sidewalk", "Sirang bangketa"),
    OTHER("Other hazard", "Ibang panganib");

    public final String label;
    public final String labelFil;

    Category(String label, String labelFil) {
        this.label = label;
        this.labelFil = labelFil;
    }

    public String label(String language) {
        return "fil".equals(language) ? labelFil : label;
    }

    public static Category parse(String value) {
        if (value == null) return null;
        for (Category c : values()) if (c.name().equalsIgnoreCase(value.trim())) return c;
        return null;
    }
}
