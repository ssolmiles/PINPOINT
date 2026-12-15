package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.Map;

/** A news article or update shared on a specific hazard (News Link Integration). */
public class NewsLink {
    public long id;
    public String url;
    public String title;
    public long addedBy;
    public long addedAt;

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "url", url, "title", title, "addedBy", addedBy, "addedAt", addedAt);
    }

    public static NewsLink fromMap(Map<String, Object> m) {
        NewsLink n = new NewsLink();
        n.id = Json.lng(m, "id", 0);
        n.url = Json.str(m, "url");
        n.title = Json.str(m, "title");
        n.addedBy = Json.lng(m, "addedBy", 0);
        n.addedAt = Json.lng(m, "addedAt", 0);
        return n;
    }
}
