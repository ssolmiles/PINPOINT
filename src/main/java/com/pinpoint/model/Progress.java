package com.pinpoint.model;

/** How far a verified hazard is from being fixed. Set by an admin. */
public enum Progress {
    OPEN("Open"),
    IN_PROGRESS("In progress"),
    RESOLVED("Resolved");

    public final String label;

    Progress(String label) { this.label = label; }
}
