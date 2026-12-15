package com.pinpoint.model;

/**
 * The colour code shown on pins, chips and the "Your area at a glance" card.
 * Red = long unresolved, amber = recently reported / in progress, green = resolved.
 */
public enum HazardLevel {
    LONG_UNRESOLVED("Long unresolved", "red"),
    IN_PROGRESS("In progress", "amber"),
    RESOLVED("Resolved", "green");

    public final String label;
    public final String color;

    HazardLevel(String label, String color) {
        this.label = label;
        this.color = color;
    }
}
