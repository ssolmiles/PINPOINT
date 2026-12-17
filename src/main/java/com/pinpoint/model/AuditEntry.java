package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.Map;

/** One line in the admin activity log: who did what to which report or account, and when. */
public class AuditEntry {
    public long id;
    public long at;
    public long adminId;
    public String action;     // VERIFIED, REJECTED, EDITED, DELETED, PROGRESS, RESOLVED, BLOCKED, UNBLOCKED, OFFICIAL_ADDED
    public Long reportId;
    public Long userId;
    public String detail;     // reason or note, as the admin typed it

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "at", at, "adminId", adminId, "action", action,
                "reportId", reportId, "userId", userId, "detail", detail);
    }

    public static AuditEntry fromMap(Map<String, Object> m) {
        AuditEntry a = new AuditEntry();
        a.id = Json.lng(m, "id", 0);
        a.at = Json.lng(m, "at", 0);
        a.adminId = Json.lng(m, "adminId", 0);
        a.action = Json.str(m, "action");
        a.reportId = m.get("reportId") instanceof Number n ? n.longValue() : null;
        a.userId = m.get("userId") instanceof Number n ? n.longValue() : null;
        a.detail = Json.str(m, "detail");
        return a;
    }
}
