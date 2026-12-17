package com.pinpoint.service;

import com.pinpoint.model.HazardLevel;
import com.pinpoint.model.Progress;
import com.pinpoint.model.Report;

/**
 * Public Accountability Tracker rules.
 * Aging starts when a report is first submitted and stops when it is resolved.
 */
public final class Hazard {
    public static final long DAY_MS = 24L * 60 * 60 * 1000;

    private Hazard() { }

    public static long ageDays(Report r, long now) {
        long end = r.progress == Progress.RESOLVED && r.resolvedAt > 0 ? r.resolvedAt : now;
        return Math.max(0, (end - r.createdAt) / DAY_MS);
    }

    /**
     * Pin colour: green when resolved, yellow while an official is working on it, otherwise orange for its
     * first week and red from day {@code longUnresolvedDays} (8 by default) on.
     */
    public static HazardLevel level(Report r, long now, int longUnresolvedDays) {
        if (r.progress == Progress.RESOLVED) return HazardLevel.RESOLVED;
        if (r.progress == Progress.IN_PROGRESS) return HazardLevel.IN_PROGRESS;
        return ageDays(r, now) >= longUnresolvedDays ? HazardLevel.LONG_UNRESOLVED : HazardLevel.UNRESOLVED;
    }

}
