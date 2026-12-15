package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.Map;

/** One user's reaction on one report (a user can toggle each reaction type once). */
public class Reaction {
    public long reportId;
    public long userId;
    public ReactionType type;
    public long createdAt;

    public Map<String, Object> toMap() {
        return Json.obj("reportId", reportId, "userId", userId, "type", type, "createdAt", createdAt);
    }

    public static Reaction fromMap(Map<String, Object> m) {
        Reaction r = new Reaction();
        r.reportId = Json.lng(m, "reportId", 0);
        r.userId = Json.lng(m, "userId", 0);
        r.type = ReactionType.parse(Json.str(m, "type"));
        r.createdAt = Json.lng(m, "createdAt", 0);
        return r;
    }
}
