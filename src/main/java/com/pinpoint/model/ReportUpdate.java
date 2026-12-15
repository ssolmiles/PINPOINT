package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.Map;

/** One entry in a report's public update history ("view updates" on the feed). */
public class ReportUpdate {
    public long at;
    public String kind;   // SUBMITTED, EDITED, VERIFIED, REJECTED, PROGRESS, RESOLVED, NEWS, DELETED
    public String text;

    public ReportUpdate() { }

    public ReportUpdate(long at, String kind, String text) {
        this.at = at;
        this.kind = kind;
        this.text = text;
    }

    public Map<String, Object> toMap() {
        return Json.obj("at", at, "kind", kind, "text", text);
    }

    public static ReportUpdate fromMap(Map<String, Object> m) {
        return new ReportUpdate(Json.lng(m, "at", 0), Json.str(m, "kind"), Json.str(m, "text"));
    }
}
