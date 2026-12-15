package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.Map;

/** A local official or office that can be credited when a hazard is resolved (Accountability Leaderboard). */
public class Official {
    public long id;
    public String name;
    public String position;
    public String description;

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "name", name, "position", position, "description", description);
    }

    public static Official fromMap(Map<String, Object> m) {
        Official o = new Official();
        o.id = Json.lng(m, "id", 0);
        o.name = Json.str(m, "name");
        o.position = Json.str(m, "position");
        o.description = Json.str(m, "description");
        return o;
    }
}
