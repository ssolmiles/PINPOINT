package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.Map;

/**
 * A barangay captain or city office. Residents tag them on a report, they fix it and send proof,
 * and approved fixes count on the Accountability Leaderboard.
 */
public class Official {
    public long id;
    public String name;
    public String position;
    public String description;
    /** Filipino description; English is shown when there is none. */
    public String descriptionFil;
    /** The barangay a captain serves; null for city offices. */
    public String barangay;
    /** Hidden from the public leaderboard by a moderator (with the reason in the activity log). */
    public boolean hidden;

    public boolean isCaptain() { return barangay != null; }

    public Map<String, Object> toMap() {
        return Json.obj("id", id, "name", name, "position", position, "description", description,
                "descriptionFil", descriptionFil, "barangay", barangay, "hidden", hidden);
    }

    public static Official fromMap(Map<String, Object> m) {
        Official o = new Official();
        o.id = Json.lng(m, "id", 0);
        o.name = Json.str(m, "name");
        o.position = Json.str(m, "position");
        o.description = Json.str(m, "description");
        o.descriptionFil = Json.str(m, "descriptionFil");
        o.barangay = Json.str(m, "barangay");
        o.hidden = Json.bool(m, "hidden", false);
        return o;
    }
}
