package com.pinpoint.db;

import com.pinpoint.model.AuditEntry;
import com.pinpoint.model.Comment;
import com.pinpoint.model.Notification;
import com.pinpoint.model.Official;
import com.pinpoint.model.Reaction;
import com.pinpoint.model.Report;
import com.pinpoint.model.User;
import com.pinpoint.util.Json;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The PINPOINT database: users, reports, pins, comments, reactions, notifications and officials.
 *
 * Data lives in memory and is saved after every change to a {@link Store}: the JSON file data/pinpoint-db.json
 * (default, no setup) or MySQL (db.type=mysql in config/pinpoint.properties; see {@link MySqlStore}).
 * The services and API never touch storage directly.
 *
 * Thread safety: the HTTP router runs every API call while holding this object's lock.
 */
public class Database {
    public final List<User> users = new ArrayList<>();
    public final List<Report> reports = new ArrayList<>();
    public final List<Comment> comments = new ArrayList<>();
    public final List<Reaction> reactions = new ArrayList<>();
    public final List<Notification> notifications = new ArrayList<>();
    public final List<Official> officials = new ArrayList<>();
    public final List<AuditEntry> audit = new ArrayList<>();     // audit trail: admin, officials and residents
    /** The audit trail keeps the newest entries; older ones drop off so the data file stays small. */
    public static final int AUDIT_MAX = 20_000;

    private long nextUserId = 1;
    private long nextReportId = 1;
    private long nextReportNumber = 1048;   // public codes start at PP-1048, as in the original design
    private long nextCommentId = 1;
    private long nextNotificationId = 1;
    private long nextOfficialId = 1;
    private long nextNewsId = 1;
    private long nextAuditId = 1;
    private long nextProofId = 1;

    private final Store store;

    /** The JSON-file database in this folder (tests and tools). */
    public Database(Path dataDir) throws IOException {
        this(new JsonFileStore(dataDir));
    }

    public Database(Store store) throws IOException {
        this.store = store;
        Map<String, Object> root = store.load();
        if (root != null) {
            apply(root);
            store.baseline(snapshot());
        }
    }

    /** The store named in the settings: MySQL when db.type=mysql (importing the JSON file the first time), else the JSON file. */
    public static Database open(com.pinpoint.config.AppConfig config) throws IOException {
        JsonFileStore file = new JsonFileStore(config.dataDir);
        Store store = "mysql".equalsIgnoreCase(config.dbType)
                ? new MySqlStore(config.dbUrl, config.dbUser, config.dbPassword, file) : file;
        Database db = new Database(store);
        System.out.println("[db] Storage: " + store.describe());
        return db;
    }

    public boolean isEmpty() { return users.isEmpty(); }

    // ------------------------------------------------------------------ id generation

    public long newUserId() { return nextUserId++; }
    public long newReportId() { return nextReportId++; }
    public String newReportCode() { return "PP-" + (nextReportNumber++); }
    public long newCommentId() { return nextCommentId++; }
    public long newNotificationId() { return nextNotificationId++; }
    public long newOfficialId() { return nextOfficialId++; }
    public long newNewsId() { return nextNewsId++; }
    public long newAuditId() { return nextAuditId++; }
    public long newProofId() { return nextProofId++; }

    // ------------------------------------------------------------------ lookups

    public Optional<User> userById(long id) {
        return users.stream().filter(u -> u.id == id).findFirst();
    }

    public Optional<User> userByEmail(String email) {
        if (email == null) return Optional.empty();
        String e = email.trim().toLowerCase();
        return users.stream().filter(u -> u.email.equals(e)).findFirst();
    }

    public Optional<User> userByUsername(String username) {
        if (username == null) return Optional.empty();
        return users.stream().filter(u -> u.username != null && u.username.equalsIgnoreCase(username.trim())).findFirst();
    }

    public Optional<Report> reportById(long id) {
        return reports.stream().filter(r -> r.id == id).findFirst();
    }

    public Optional<Report> reportByCode(String code) {
        return reports.stream().filter(r -> r.code.equalsIgnoreCase(code)).findFirst();
    }

    public Optional<Official> officialById(long id) {
        return officials.stream().filter(o -> o.id == id).findFirst();
    }

    /** The captain of a barangay (exact name from the barangay list). */
    public Optional<Official> captainOf(String barangay) {
        if (barangay == null) return Optional.empty();
        return officials.stream().filter(o -> barangay.equalsIgnoreCase(o.barangay)).findFirst();
    }

    /** The account an official signs in with. */
    public Optional<User> accountOf(long officialId) {
        return users.stream().filter(u -> u.officialId != null && u.officialId == officialId).findFirst();
    }

    /**
     * Adds a line to the audit trail (QA, Josh: track all activity, by admin, officials and residents).
     * The caller saves. Role is how the actor acted: ADMIN, OFFICIAL or RESIDENT.
     */
    public void log(User actor, String action, Long reportId, Long userId, String detail) {
        if (actor == null) return;
        AuditEntry a = new AuditEntry();
        a.id = newAuditId();
        a.at = System.currentTimeMillis();
        a.actorId = actor.id;
        a.role = actor.isAdmin() ? "ADMIN" : actor.isOfficial() ? "OFFICIAL" : "RESIDENT";
        a.action = action;
        a.reportId = reportId;
        a.userId = userId;
        a.detail = detail == null || detail.isBlank() ? null : detail.length() > 300 ? detail.substring(0, 300) + "…" : detail;
        audit.add(a);
        if (audit.size() > AUDIT_MAX) audit.subList(0, audit.size() - AUDIT_MAX).clear();
    }

    /** The sign-in accounts of these officials (for their inbox). */
    public List<User> accountsOf(java.util.Collection<Long> officialIds) {
        return users.stream().filter(u -> u.officialId != null && officialIds.contains(u.officialId)).toList();
    }

    public List<User> admins() {
        return users.stream().filter(User::isAdmin).toList();
    }

    public Optional<Comment> commentById(long id) {
        return comments.stream().filter(c -> c.id == id).findFirst();
    }

    // ------------------------------------------------------------------ persistence

    public void save() {
        store.save(snapshot());
    }

    private Map<String, Object> snapshot() {
        return Json.obj(
                "version", 1,
                "counters", Json.obj(
                        "user", nextUserId, "report", nextReportId, "reportNumber", nextReportNumber,
                        "comment", nextCommentId, "notification", nextNotificationId,
                        "official", nextOfficialId, "news", nextNewsId, "audit", nextAuditId, "proof", nextProofId),
                "users", users.stream().map(User::toMap).toList(),
                "reports", reports.stream().map(Report::toMap).toList(),
                "comments", comments.stream().map(Comment::toMap).toList(),
                "reactions", reactions.stream().map(Reaction::toMap).toList(),
                "notifications", notifications.stream().map(Notification::toMap).toList(),
                "officials", officials.stream().map(Official::toMap).toList(),
                "audit", audit.stream().map(AuditEntry::toMap).toList());
    }

    @SuppressWarnings("unchecked")
    private void apply(Map<String, Object> root) {
        Map<String, Object> c = root.get("counters") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        nextUserId = Json.lng(c, "user", 1);
        nextReportId = Json.lng(c, "report", 1);
        nextReportNumber = Json.lng(c, "reportNumber", 1048);
        nextCommentId = Json.lng(c, "comment", 1);
        nextNotificationId = Json.lng(c, "notification", 1);
        nextOfficialId = Json.lng(c, "official", 1);
        nextNewsId = Json.lng(c, "news", 1);
        nextAuditId = Json.lng(c, "audit", 1);
        nextProofId = Json.lng(c, "proof", 1);
        for (Map<String, Object> m : Json.list(root, "users")) users.add(User.fromMap(m));
        for (Map<String, Object> m : Json.list(root, "reports")) reports.add(Report.fromMap(m));
        for (Map<String, Object> m : Json.list(root, "comments")) comments.add(Comment.fromMap(m));
        for (Map<String, Object> m : Json.list(root, "reactions")) reactions.add(Reaction.fromMap(m));
        for (Map<String, Object> m : Json.list(root, "notifications")) notifications.add(Notification.fromMap(m));
        for (Map<String, Object> m : Json.list(root, "officials")) officials.add(Official.fromMap(m));
        for (Map<String, Object> m : Json.list(root, "audit")) audit.add(AuditEntry.fromMap(m));
    }
}
