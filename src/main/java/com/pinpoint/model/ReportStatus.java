package com.pinpoint.model;

/** Moderation status shown in "My Reports" (Verified, Pending, Rejected, Deleted). */
public enum ReportStatus {
    PENDING("Pending"),
    VERIFIED("Verified"),
    REJECTED("Rejected"),
    DELETED("Deleted");

    public final String label;

    ReportStatus(String label) { this.label = label; }
}
