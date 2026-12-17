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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The PINPOINT database: users, reports, pins, comments, reactions, notifications and officials.
 *
 * Data lives in memory and is written to data/pinpoint-db.json after every change
 * (write to a temp file, then an atomic rename, so a crash never leaves a half-written file).
 * That is plenty for a pilot area. To move to MySQL later, keep these method names and
 * re-implement them with JDBC; the services and API do not touch the file directly.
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
    public final List<AuditEntry> audit = new ArrayList<>();     // admin activity log

    private long nextUserId = 1;
    private long nextReportId = 1;
    private long nextReportNumber = 1048;   // public codes start at PP-1048, as in the original design
    private long nextCommentId = 1;
    private long nextNotificationId = 1;
    private long nextOfficialId = 1;
    private long nextNewsId = 1;
    private long nextAuditId = 1;
    private long nextProofId = 1;

    private final Path file;

    public Database(Path dataDir) throws IOException {
        Files.createDirectories(dataDir);
        this.file = dataDir.resolve("pinpoint-db.json");
        if (Files.exists(file)) load();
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

    public List<User> admins() {
        return users.stream().filter(User::isAdmin).toList();
    }

    public Optional<Comment> commentById(long id) {
        return comments.stream().filter(c -> c.id == id).findFirst();
    }

    // ------------------------------------------------------------------ persistence

    public void save() {
        Map<String, Object> root = Json.obj(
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
        try {
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, Json.write(root), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save the database: " + e.getMessage(), e);
        }
    }

    @SuppressWarnings("unchecked")
    private void load() throws IOException {
        Map<String, Object> root = Json.parseObject(Files.readString(file, StandardCharsets.UTF_8));
        Map<String, Object> c = (Map<String, Object>) root.get("counters");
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
