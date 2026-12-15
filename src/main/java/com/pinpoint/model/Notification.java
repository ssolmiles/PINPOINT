package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.List;
import java.util.Map;

/**
 * An Inbox item. Links straight to the related report. The text is kept as a {@code Messages} key with its values,
 * so it is shown in whichever language the reader uses now; {@code message} is the text as first written.
 */
public class Notification {
    public long id;
    public long userId;
    public NotificationType type;
    public long reportId;
    public String message;
    public String messageKey;
    public List<String> values = List.of();
    public long createdAt;
    public boolean read;

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "userId", userId, "type", type, "reportId", reportId,
                "message", message, "messageKey", messageKey, "values", values, "createdAt", createdAt, "read", read);
    }

    public static Notification fromMap(Map<String, Object> m) {
        Notification n = new Notification();
        n.id = Json.lng(m, "id", 0);
        n.userId = Json.lng(m, "userId", 0);
        n.type = NotificationType.valueOf(Json.str(m, "type"));
        n.reportId = Json.lng(m, "reportId", 0);
        n.message = Json.str(m, "message");
        n.messageKey = Json.str(m, "messageKey");
        n.values = Json.strList(m, "values");
        n.createdAt = Json.lng(m, "createdAt", 0);
        n.read = Json.bool(m, "read", false);
        return n;
    }
}
