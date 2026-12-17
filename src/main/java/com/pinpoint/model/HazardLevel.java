package com.pinpoint.model;

/**
 * The colour code shown on pins, chips and the "Your area at a glance" card.
 * Orange = unresolved for under a week, red = long unresolved (8 days and beyond),
 * yellow = an official is working on it, green = resolved with approved proof.
 * The colour name "amber" is the yellow pin.
 */
public enum HazardLevel {
    LONG_UNRESOLVED("Long unresolved", "red"),
    UNRESOLVED("Unresolved", "orange"),
    IN_PROGRESS("In progress", "amber"),
    RESOLVED("Resolved", "green");

    public final String label;
    public final String color;

    HazardLevel(String label, String color) {
        this.label = label;
        this.color = color;
    }
}
