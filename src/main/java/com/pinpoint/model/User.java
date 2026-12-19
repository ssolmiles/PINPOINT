package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A registered PINPOINT account (resident, admin or official). Plain data holder persisted to the database file. */
public class User {
    public long id;
    public String email;
    public String username;            // the @handle: unique, shown next to the display name
    /** QA (Mari, revision D): the name people see, e.g. "Sara Cruz"; kept apart from the @username. */
    public String displayName;
    public String address;
    public String passwordHash;
    public String passwordSalt;
    public Role role = Role.USER;
    public String language = "en";      // "en" or "fil"
    public String theme = "system";     // "light", "dark" or "system"
    public long createdAt;
    public boolean suspended;
    public List<String> recentSearches = new ArrayList<>();
    /** Previous password hashes (salt:hash), newest first; never stores plaintext. */
    public List<String> previousPasswords = new ArrayList<>();
    /** For OFFICIAL accounts: the captain or office this account acts for. */
    public Long officialId;

    public boolean isAdmin() { return role == Role.ADMIN; }
    public boolean isOfficial() { return role == Role.OFFICIAL && officialId != null; }
    /** Only residents drop pins; admins and officials see the map in view mode. */
    public boolean isResident() { return role == Role.USER; }

    /** Public name: the username chosen at registration (older accounts fall back to the email's first part). */
    public String publicName() {
        if (isAdmin()) return "PINPOINT Moderator";
        if (username != null && !username.isBlank()) return username;
        return email.substring(0, email.indexOf('@'));
    }

    /** The name shown on reports, comments, notifications and the profile: the display name, or the username for
     *  accounts made before display names existed. */
    public String shownName() {
        if (isAdmin()) return "PINPOINT Moderator";
        if (displayName != null && !displayName.isBlank()) return displayName;
        return publicName();
    }

    /** "@sara_c" for residents, shown next to the display name; null for the admin and officials. */
    public String handle() {
        return role == Role.USER && username != null && !username.isBlank() ? "@" + username : null;
    }

    /** Account name built from the email: "alex.rivera@…" becomes "Alex Rivera". Shown to its owner and to admins only. */
    public String fullName() {
        if (isAdmin()) return "PINPOINT Moderator";
        if (role == Role.OFFICIAL && username != null) return username;
        if (displayName != null && !displayName.isBlank()) return displayName;
        StringBuilder out = new StringBuilder();
        for (String part : email.substring(0, email.indexOf('@')).split("[._\\-+\\d]+")) {
            if (part.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return out.isEmpty() ? "Resident" : out.toString();
    }

    public Map<String, Object> toMap() {
        return Json.obj(
                "id", id, "email", email, "username", username, "displayName", displayName, "address", address,
                "passwordHash", passwordHash, "passwordSalt", passwordSalt,
                "role", role, "language", language, "theme", theme,
                "createdAt", createdAt, "suspended", suspended,
                "recentSearches", recentSearches, "previousPasswords", previousPasswords, "officialId", officialId);
    }

    public static User fromMap(Map<String, Object> m) {
        User u = new User();
        u.id = Json.lng(m, "id", 0);
        u.email = Json.str(m, "email");
        u.username = Json.str(m, "username");
        u.displayName = Json.str(m, "displayName");
        u.address = Json.str(m, "address");
        u.passwordHash = Json.str(m, "passwordHash");
        u.passwordSalt = Json.str(m, "passwordSalt");
        u.role = Role.valueOf(Json.str(m, "role"));
        u.language = Json.str(m, "language");
        u.theme = Json.str(m, "theme");
        u.createdAt = Json.lng(m, "createdAt", 0);
        u.suspended = Json.bool(m, "suspended", false);
        u.recentSearches = Json.strList(m, "recentSearches");
        u.previousPasswords = Json.strList(m, "previousPasswords");
        u.officialId = m.get("officialId") instanceof Number n ? n.longValue() : null;
        return u;
    }
}
