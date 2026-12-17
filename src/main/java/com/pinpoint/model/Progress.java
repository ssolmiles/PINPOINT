package com.pinpoint.model;

/**
 * How far a verified hazard is from being fixed.
 * OPEN: verified, nobody working on it yet. IN_PROGRESS: an official started work or sent proof.
 * RESOLVED: the admin approved the official's proof. NOT_RESOLVED: the admin did not accept the proof
 * (or reopened a resolved hazard); the official has to fix it and send new proof.
 */
public enum Progress {
    OPEN("Open"),
    IN_PROGRESS("In progress"),
    RESOLVED("Resolved"),
    NOT_RESOLVED("Not resolved");

    public final String label;

    Progress(String label) { this.label = label; }
}
