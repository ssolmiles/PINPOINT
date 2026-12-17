package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.Map;

/**
 * One line in the audit trail: who did what to which report or account, and when. Since the QA round of
 * 18 December (Josh's tab) it records every role: the admin, officials and residents.
 */
public class AuditEntry {
    public long id;
    public long at;
    public long actorId;
    /** ADMIN, OFFICIAL or RESIDENT, as the actor was when they acted. */
    public String role;
    public String action;     // e.g. VERIFIED, REPORT_SUBMITTED, WORK_STARTED, SIGNED_IN (see the Activity log screen)
    public Long reportId;
    public Long userId;
    public String detail;     // reason or note, as typed

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "at", at, "actorId", actorId, "role", role, "action", action,
                "reportId", reportId, "userId", userId, "detail", detail);
    }

    public static AuditEntry fromMap(Map<String, Object> m) {
        AuditEntry a = new AuditEntry();
        a.id = Json.lng(m, "id", 0);
        a.at = Json.lng(m, "at", 0);
        // Entries written before 18 December only had admins, stored as "adminId".
        a.actorId = m.containsKey("actorId") ? Json.lng(m, "actorId", 0) : Json.lng(m, "adminId", 0);
        a.role = m.get("role") instanceof String s ? s : "ADMIN";
        a.action = Json.str(m, "action");
        a.reportId = m.get("reportId") instanceof Number n ? n.longValue() : null;
        a.userId = m.get("userId") instanceof Number n ? n.longValue() : null;
        a.detail = Json.str(m, "detail");
        return a;
    }
}
