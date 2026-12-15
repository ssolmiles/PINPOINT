package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.Map;

/** A community comment on a verified report. Deleting is a soft delete. */
public class Comment {
    public long id;
    public long reportId;
    public long userId;
    public String text;
    public long createdAt;
    public boolean deleted;

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "reportId", reportId, "userId", userId, "text", text,
                "createdAt", createdAt, "deleted", deleted);
    }

    public static Comment fromMap(Map<String, Object> m) {
        Comment c = new Comment();
        c.id = Json.lng(m, "id", 0);
        c.reportId = Json.lng(m, "reportId", 0);
        c.userId = Json.lng(m, "userId", 0);
        c.text = Json.str(m, "text");
        c.createdAt = Json.lng(m, "createdAt", 0);
        c.deleted = Json.bool(m, "deleted", false);
        return c;
    }
}
