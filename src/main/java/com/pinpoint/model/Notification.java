package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.Map;

/** An Inbox item. Links straight to the related report. */
public class Notification {
    public long id;
    public long userId;
    public NotificationType type;
    public long reportId;
    public String message;
    public long createdAt;
    public boolean read;

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "userId", userId, "type", type, "reportId", reportId,
                "message", message, "createdAt", createdAt, "read", read);
    }

    public static Notification fromMap(Map<String, Object> m) {
        Notification n = new Notification();
        n.id = Json.lng(m, "id", 0);
        n.userId = Json.lng(m, "userId", 0);
        n.type = NotificationType.valueOf(Json.str(m, "type"));
        n.reportId = Json.lng(m, "reportId", 0);
        n.message = Json.str(m, "message");
        n.createdAt = Json.lng(m, "createdAt", 0);
        n.read = Json.bool(m, "read", false);
        return n;
    }
}
