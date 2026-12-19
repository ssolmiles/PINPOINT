package com.pinpoint.service;

import com.pinpoint.db.Database;
import com.pinpoint.http.ApiException;
import com.pinpoint.model.AuditEntry;
import com.pinpoint.model.NotificationType;
import com.pinpoint.model.Official;
import com.pinpoint.model.Progress;
import com.pinpoint.model.Proof;
import com.pinpoint.model.Role;
import com.pinpoint.model.Report;
import com.pinpoint.model.ReportStatus;
import com.pinpoint.model.ReportUpdate;
import com.pinpoint.model.User;
import com.pinpoint.util.Json;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Module H (Verification Protocol), admin image moderation, progress/resolution updates and officials.
 */
public class AdminService {
    private final Database db;
    private final NotificationService notifications;
    private final ProfanityFilter profanity;

    public AdminService(Database db, NotificationService notifications, ProfanityFilter profanity) {
        this.db = db;
        this.notifications = notifications;
        this.profanity = profanity;
    }

    /**
     * The order a report moves through Admin Mode: Pending → Verified → In progress → Resolved or Not resolved.
     * Not admitted (rejected at review) and Deleted sit outside that flow.
     */
    public static final List<String> STAGES = List.of("PENDING", "VERIFIED", "IN_PROGRESS", "RESOLVED", "NOT_RESOLVED",
            "REJECTED", "DELETED");

    public static String stage(Report r) {
        return switch (r.status) {
            case PENDING -> "PENDING";
            case REJECTED -> "REJECTED";
            case DELETED -> "DELETED";
            case VERIFIED -> r.progress == Progress.OPEN ? "VERIFIED" : r.progress.name();
        };
    }

    /**
     * Admin Mode lists, one per stage (QA: every report shows up, demo data included).
     * Pending and Verified are oldest first, so nothing waits forever; In progress puts proof waiting for review
     * first; the others show the latest change first. The search matches the ID, title, place, hazard type or reporter.
     */
    public List<Report> reports(String stageRaw, String query) {
        String stage = stageRaw == null || stageRaw.isBlank() ? "PENDING" : stageRaw.trim().toUpperCase(Locale.ROOT);
        boolean all = "ALL".equals(stage); // QA (Josh): an "All" view next to the stage tabs
        if (!all && !STAGES.contains(stage)) {
            throw ApiException.badRequest("INVALID_STATUS", "Choose a stage from the list.", "status");
        }
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        Comparator<Report> latest = Comparator.comparingLong((Report r) -> r.updatedAt).reversed();
        Comparator<Report> order = switch (stage) {
            case "PENDING", "VERIFIED" -> Comparator.comparingLong(r -> r.createdAt);
            case "IN_PROGRESS" -> Comparator.comparing((Report r) -> r.waitingProof() == null).thenComparing(latest);
            default -> latest;
        };
        return db.reports.stream().filter(r -> all || stage(r).equals(stage))
                .filter(r -> q.isEmpty() || haystack(r).contains(q))
                .sorted(order).toList();
    }

    private String haystack(Report r) {
        String owner = db.userById(r.ownerId).map(User::publicName).orElse("");
        return (r.code + " " + r.title + " " + r.locationText + " " + r.category.label + " " + r.category.labelFil + " " + owner)
                .toLowerCase(Locale.ROOT);
    }

    /** Dashboard summary at the top of Admin Mode. */
    public Map<String, Object> summary(int longUnresolvedDays) {
        long now = System.currentTimeMillis();
        Map<String, Object> m = new LinkedHashMap<>();
        for (String s : STAGES) m.put(s, db.reports.stream().filter(r -> stage(r).equals(s)).count());
        m.put("ALL", (long) db.reports.size());
        List<Report> live = db.reports.stream().filter(Report::isPublic).toList();
        m.put("proofWaiting", live.stream().filter(r -> r.waitingProof() != null).count());
        m.put("longUnresolved", live.stream()
                .filter(r -> Hazard.level(r, now, longUnresolvedDays) == com.pinpoint.model.HazardLevel.LONG_UNRESOLVED).count());
        m.put("submittedToday", db.reports.stream().filter(r -> now - r.createdAt < Hazard.DAY_MS).count());
        m.put("users", db.users.stream().filter(User::isResident).count());
        m.put("officials", db.users.stream().filter(u -> u.role == Role.OFFICIAL).count());
        m.put("blocked", db.users.stream().filter(u -> u.suspended).count());
        return m;
    }

    /**
     * User management: every account with its record, searchable by name, barangay or email.
     * kind: residents, officials, blocked, or anything else for all accounts.
     */
    public List<Map<String, Object>> users(String query, String kind) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> out = new ArrayList<>();
        for (User u : db.users) {
            if ("residents".equals(kind) && !u.isResident()) continue;
            if ("officials".equals(kind) && u.role != Role.OFFICIAL) continue;
            if ("blocked".equals(kind) && !u.suspended) continue;
            String name = u.shownName();
            String brgy = Places.barangayOf(u.address);
            String hay = name + " " + (u.username == null ? "" : u.username) + " " + (brgy == null ? "" : brgy) + " " + (u.role == Role.OFFICIAL ? u.email : "");
            if (!q.isEmpty() && !hay.toLowerCase(Locale.ROOT).contains(q)) continue;
            List<Report> theirs = db.reports.stream().filter(r -> r.ownerId == u.id).toList();
            Map<String, Object> m = Json.obj("id", u.id, "name", name, "handle", u.handle(), "barangay", brgy, "role", u.role,
                    "isAdmin", u.isAdmin(), "suspended", u.suspended,
                    "createdAt", u.createdAt, "reports", theirs.size(),
                    "verified", theirs.stream().filter(Report::isPublic).count(),
                    "pending", theirs.stream().filter(r -> r.status == ReportStatus.PENDING).count(),
                    "rejected", theirs.stream().filter(r -> r.status == ReportStatus.REJECTED).count());
            if (u.role == Role.OFFICIAL && u.officialId != null) {
                long oid = u.officialId;
                List<Report> tagged = db.reports.stream().filter(r -> r.isPublic() && r.taggedOfficialIds.contains(oid)).toList();
                m.put("email", u.email);
                m.put("officialId", oid);
                m.put("position", db.officialById(oid).map(o -> o.position).orElse(null));
                m.put("openTasks", tagged.stream().filter(r -> r.progress != Progress.RESOLVED).count());
                m.put("resolvedTasks", db.reports.stream().filter(r -> r.isPublic() && r.progress == Progress.RESOLVED
                        && r.resolvedByOfficialId != null && r.resolvedByOfficialId == oid).count());
            }
            out.add(m);
        }
        out.sort(Comparator.comparing((Map<String, Object> m) -> !(Boolean) m.get("suspended"))
                .thenComparing(m -> -((Number) m.get("rejected")).longValue())
                .thenComparing(m -> String.valueOf(m.get("name")).toLowerCase(Locale.ROOT)));
        return out;
    }

    /** Activity log: the latest admin actions, newest first, with names resolved for display. */
    public static final List<String> AUDIT_ROLES = List.of("ADMIN", "OFFICIAL", "RESIDENT");

    /**
     * The audit trail, newest first: every role, or one (ADMIN, OFFICIAL, RESIDENT), optionally for one report
     * or one account (as actor or as the account acted on).
     */
    public Map<String, Object> activity(String roleRaw, Long reportId, Long userId, int limit) {
        String role = roleRaw == null || roleRaw.isBlank() || "ALL".equalsIgnoreCase(roleRaw) ? null : roleRaw.toUpperCase();
        if (role != null && !AUDIT_ROLES.contains(role)) {
            throw ApiException.badRequest("INVALID_ROLE", "Choose All, Admin, Officials or Residents.", "role");
        }
        List<Map<String, Object>> out = new ArrayList<>();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String r : AUDIT_ROLES) counts.put(r, 0L);
        for (int i = db.audit.size() - 1; i >= 0; i--) {
            AuditEntry a = db.audit.get(i);
            if (reportId != null && !reportId.equals(a.reportId)) continue;
            if (userId != null && a.actorId != userId && !userId.equals(a.userId)) continue;
            counts.merge(a.role, 1L, Long::sum);
            if (role != null && !role.equals(a.role)) continue;
            if (out.size() < limit) out.add(entry(a));
        }
        return Json.obj("items", out, "counts", counts, "total", counts.values().stream().mapToLong(Long::longValue).sum());
    }

    private Map<String, Object> entry(AuditEntry a) {
        Report r = a.reportId == null ? null : db.reportById(a.reportId).orElse(null);
        User actor = db.userById(a.actorId).orElse(null);
        String actorName = actor == null ? ("ADMIN".equals(a.role) ? "PINPOINT Moderator" : "Deleted account")
                : actor.officialId != null ? db.officialById(actor.officialId).map(o -> o.name).orElse(actor.shownName())
                : actor.shownName();
        return Json.obj("id", a.id, "at", a.at, "action", a.action, "detail", a.detail,
                "role", a.role, "actorId", a.actorId, "actor", actorName,
                "reportId", a.reportId, "reportCode", r == null ? null : r.code, "reportTitle", r == null ? null : r.title,
                "userId", a.userId, "userName", a.userId == null ? null : db.userById(a.userId).map(User::shownName).orElse(null));
    }

    private void audit(User admin, String action, Long reportId, Long userId, String detail) {
        db.log(admin, action, reportId, userId, detail);
    }

    /** A report can only be verified with photo evidence that is still attached (QA: no Verified without a photo). */
    static boolean hasPhoto(Report r) {
        return r.photoFile != null && !r.photoRemoved;
    }

    /**
     * Step 1 of the protocol: is the submitter's account eligible, and is there photo evidence?
     * Each check has a key the browser turns into a sentence in the user's language.
     */
    public Map<String, Object> eligibility(Report r) {
        User owner = db.userById(r.ownerId).orElse(null);
        List<Object> checks = new ArrayList<>();
        long now = System.currentTimeMillis();
        boolean active = owner != null && !owner.suspended;
        long rejected = db.reports.stream().filter(x -> x.ownerId == r.ownerId && x.status == ReportStatus.REJECTED).count();
        long joinedDays = owner == null ? 0 : (now - owner.createdAt) / Hazard.DAY_MS;
        boolean photo = hasPhoto(r);
        checks.add(Json.obj("key", "active", "ok", active));
        checks.add(Json.obj("key", "rejections", "n", rejected, "ok", rejected < 3));
        checks.add(Json.obj("key", "photo", "ok", photo));
        checks.add(Json.obj("key", "member", "n", joinedDays, "ok", true));
        boolean eligible = active && rejected < 3;
        return Json.obj("eligible", eligible, "hasPhoto", photo, "checks", checks,
                "submitterId", owner == null ? null : owner.id,
                "submitterName", owner == null ? "Former member" : owner.shownName(),
                "submitterHandle", owner == null ? null : owner.handle(),
                "submitterReports", db.reports.stream().filter(x -> x.ownerId == r.ownerId).count(),
                "submitterSuspended", owner != null && owner.suspended);
    }

    /** Step 2: evaluate the evidence and publish or reject. */
    public Report decide(User admin, long id, String decision, String reason, String note) {
        Report r = db.reportById(id).orElseThrow(() -> ApiException.notFound("That report could not be found."));
        if (r.status != ReportStatus.PENDING) {
            throw ApiException.badRequest("NOT_PENDING", "This report is not waiting for review.", null);
        }
        long now = System.currentTimeMillis();
        if ("approve".equalsIgnoreCase(decision)) {
            if (!Boolean.TRUE.equals(eligibility(r).get("eligible"))) {
                throw ApiException.badRequest("NOT_ELIGIBLE",
                        "The submitter's account is not eligible. Reject the report or lift the suspension first.", null);
            }
            if (!hasPhoto(r)) {
                throw ApiException.badRequest("PHOTO_REQUIRED",
                        "A report needs a clear photo before it can be verified. Reject it and ask for a new photo.", null);
            }
            r.status = ReportStatus.VERIFIED;
            r.verifiedAt = now;
            r.updatedAt = now;
            r.rejectReason = null;
            r.updates.add(new ReportUpdate(now, "VERIFIED", "Verified and published on the public map."));
            // Nobody tagged: the captain of the report's barangay gets it, so every verified hazard has someone on it.
            if (r.taggedOfficialIds.isEmpty()) {
                db.captainOf(Places.barangayOf(r.locationText)).ifPresent(c -> r.taggedOfficialIds.add(c.id));
            }
            notifications.notify(r.ownerId, admin.id, NotificationType.VERIFIED, r.id, true,
                    "verified", "code", r.code, "title", r.title);
            notifyOfficials(r, admin, r.taggedOfficialIds, "taggedVerified");
            audit(admin, "VERIFIED", r.id, r.ownerId, null);
        } else if ("reject".equalsIgnoreCase(decision)) {
            String why = Validator.meaningful(Validator.required(Validator.cleanText(reason), "reason"), "reason");
            Validator.maxLength(why, 200, "reason", "Reason");
            String extra = Validator.maxLength(Validator.cleanText(note), 200, "note", "Note to reporter");
            boolean hasNote = extra != null && !extra.isEmpty();
            r.status = ReportStatus.REJECTED;
            r.rejectReason = why;
            r.updatedAt = now;
            r.updates.add(new ReportUpdate(now, "REJECTED", "Not approved: " + why));
            notifications.notify(r.ownerId, admin.id, NotificationType.REJECTED, r.id, true,
                    hasNote ? "rejectedNote" : "rejected", "code", r.code, "reason", why, "note", hasNote ? extra : "");
            audit(admin, "REJECTED", r.id, r.ownerId, why);
        } else {
            throw ApiException.badRequest("INVALID_DECISION", "Choose approve or reject.", "decision");
        }
        db.save();
        return r;
    }

    private void notifyOfficials(Report r, User actor, List<Long> officialIds, String key) {
        for (long oid : officialIds) {
            db.accountOf(oid).ifPresent(acc -> notifications.notify(acc.id, actor.id, NotificationType.TASK, r.id, false,
                    key, "code", r.code, "title", r.title));
        }
    }

    private Report verifiedReport(long id) {
        return db.reportById(id).filter(Report::isPublic)
                .orElseThrow(() -> ApiException.notFound("Only verified reports can be updated."));
    }

    /**
     * Verified → In progress: the admin assigns the officials who will fix it (added to those already tagged)
     * and the pin turns yellow. Each newly assigned official gets a task in their inbox.
     */
    public Report assign(User admin, long id, List<Long> officialIds, String note) {
        Report r = verifiedReport(id);
        if (r.progress == Progress.RESOLVED) throw ApiException.badRequest("ALREADY_RESOLVED", "This report is already resolved.", null);
        // QA (Josh): once officials are assigned and the report is in progress, the assignment is fixed.
        if (r.progress == Progress.IN_PROGRESS) {
            throw ApiException.conflict("ASSIGNMENT_LOCKED",
                    "Officials are already working on this report, so the assignment can no longer be changed.");
        }
        if (officialIds == null || officialIds.isEmpty()) {
            throw ApiException.badRequest("OFFICIAL_REQUIRED", "Choose at least one official to work on it.", "officials");
        }
        List<Official> chosen = new ArrayList<>();
        for (long oid : officialIds) {
            Official o = db.officialById(oid)
                    .orElseThrow(() -> ApiException.badRequest("INVALID_OFFICIAL", "Choose an official from the list.", "officials"));
            if (!chosen.contains(o)) chosen.add(o);
        }
        String cleanNote = Validator.maxLength(Validator.cleanText(note), 200, "note", "Note");
        if (cleanNote != null && !cleanNote.isEmpty()) {
            Validator.readable(cleanNote, "note");
            profanity.check(cleanNote, "note", "note");
        }
        List<Long> added = new ArrayList<>();
        for (Official o : chosen) {
            if (!r.taggedOfficialIds.contains(o.id)) {
                r.taggedOfficialIds.add(o.id);
                added.add(o.id);
            }
        }
        long now = System.currentTimeMillis();
        String names = String.join(", ", chosen.stream().map(o -> o.name).toList());
        r.progress = Progress.IN_PROGRESS;
        r.updatedAt = now;
        r.updates.add(new ReportUpdate(now, "PROGRESS", "Marked as in progress. Assigned to " + names + "."
                + (cleanNote == null || cleanNote.isEmpty() ? "" : " Note: " + cleanNote)));
        notifications.notify(r.ownerId, admin.id, NotificationType.PROGRESS, r.id, true, "inProgress", "code", r.code);
        notifyOfficials(r, admin, added, "assigned");
        audit(admin, "IN_PROGRESS", r.id, r.ownerId, names + (cleanNote == null || cleanNote.isEmpty() ? "" : " · " + cleanNote));
        db.save();
        return r;
    }

    /**
     * The admin's check of an official's proof photo. Approve: the report is resolved and the official is
     * credited on the leaderboard. Decline (with a reason): it is not resolved, and the official sends new proof.
     */
    public Report reviewProof(User admin, long id, String decision, String reason) {
        Report r = verifiedReport(id);
        Proof p = r.waitingProof();
        if (p == null) throw ApiException.badRequest("NO_PROOF", "There is no proof waiting for review on this report.", null);
        Official o = db.officialById(p.officialId).orElse(null);
        String name = o == null ? "Former official" : o.name;
        long now = System.currentTimeMillis();
        if ("approve".equalsIgnoreCase(decision)) {
            p.status = Proof.Status.APPROVED;
            p.reviewedAt = now;
            r.progress = Progress.RESOLVED;
            r.resolvedAt = now;
            r.resolvedByOfficialId = p.officialId;
            r.updatedAt = now;
            r.updates.add(new ReportUpdate(now, "RESOLVED", "Resolved. Credited to " + name
                    + (o == null ? "" : " (" + o.position + ")") + "."));
            notifications.notify(r.ownerId, admin.id, NotificationType.TAG, r.id, true, "resolvedProof",
                    "official", name, "code", r.code);
            db.userById(p.userId).ifPresent(acc -> notifications.notify(acc.id, admin.id, NotificationType.PROOF, r.id, false,
                    "proofApproved", "code", r.code));
            audit(admin, "RESOLVED", r.id, r.ownerId, name);
        } else if ("decline".equalsIgnoreCase(decision)) {
            String why = reason(reason);
            p.status = Proof.Status.DECLINED;
            p.reviewedAt = now;
            p.reviewNote = why;
            notResolved(admin, r, why, false);
            db.userById(p.userId).ifPresent(acc -> notifications.notify(acc.id, admin.id, NotificationType.PROOF, r.id, false,
                    "proofDeclined", "code", r.code, "reason", why));
            audit(admin, "PROOF_DECLINED", r.id, r.ownerId, name + " · " + why);
        } else {
            throw ApiException.badRequest("INVALID_DECISION", "Choose approve or decline.", "decision");
        }
        db.save();
        return r;
    }

    /** Marks a verified report not resolved (for example a resolved hazard that came back), with a reason. */
    public Report markNotResolved(User admin, long id, String reason) {
        Report r = verifiedReport(id);
        if (r.progress == Progress.NOT_RESOLVED) return r;
        if (r.waitingProof() != null) {
            throw ApiException.badRequest("PROOF_WAITING", "Review the official's proof first.", null);
        }
        String why = reason(reason);
        notResolved(admin, r, why, true);
        audit(admin, "NOT_RESOLVED", r.id, r.ownerId, why);
        db.save();
        return r;
    }

    private static String reason(String raw) {
        String why = Validator.meaningful(Validator.required(Validator.cleanText(raw), "reason"), "reason");
        Validator.maxLength(why, 200, "reason", "Reason");
        Validator.readable(why, "reason");
        return why;
    }

    private void notResolved(User admin, Report r, String why, boolean tellOfficials) {
        long now = System.currentTimeMillis();
        r.progress = Progress.NOT_RESOLVED;
        r.resolvedAt = 0;
        r.resolvedByOfficialId = null;
        r.updatedAt = now;
        r.updates.add(new ReportUpdate(now, "NOT_RESOLVED", "Not resolved: " + why));
        notifications.notify(r.ownerId, admin.id, NotificationType.PROGRESS, r.id, true, "notResolved", "code", r.code, "reason", why);
        if (tellOfficials) {
            for (long oid : r.taggedOfficialIds) {
                db.accountOf(oid).ifPresent(acc -> notifications.notify(acc.id, admin.id, NotificationType.TASK, r.id, false,
                        "reopenedNotResolved", "code", r.code, "reason", why));
            }
        }
    }

    /** Leaderboard moderation: hide an official (for example disputed credits) or show them again. */
    public Official setLeaderboardHidden(User admin, long officialId, boolean hidden, String reason) {
        Official o = db.officialById(officialId).orElseThrow(() -> ApiException.notFound("That official could not be found."));
        String why = hidden ? reason(reason) : Validator.cleanText(reason);
        if (o.hidden != hidden) {
            o.hidden = hidden;
            audit(admin, hidden ? "LB_HIDDEN" : "LB_SHOWN", null, db.accountOf(o.id).map(u -> u.id).orElse(null),
                    o.name + (why == null || why.isEmpty() ? "" : " · " + why));
        }
        db.save();
        return o;
    }

    /** Admin soft delete with a reason (screen 62). The record stays; the reporter gets a deleted-report notice. */
    public Report remove(User admin, long id, String reason) {
        Report r = db.reportById(id).orElseThrow(() -> ApiException.notFound("That report could not be found."));
        if (r.status == ReportStatus.DELETED) return r;
        String why = Validator.meaningful(Validator.required(Validator.cleanText(reason), "reason"), "reason");
        Validator.maxLength(why, 200, "reason", "Reason for deletion");
        long now = System.currentTimeMillis();
        r.status = ReportStatus.DELETED;
        r.deletedAt = now;
        r.updatedAt = now;
        r.updates.add(new ReportUpdate(now, "DELETED", "Removed by a moderator: " + why));
        notifications.notify(r.ownerId, admin.id, NotificationType.DELETED, r.id, true,
                "deletedByModerator", "code", r.code, "title", r.title, "reason", why);
        // The officials it was tagged to see it leave their Tasks.
        for (User o : db.accountsOf(r.taggedOfficialIds)) {
            notifications.notify(o.id, admin.id, NotificationType.DELETED, r.id, false,
                    "removedTagged", "code", r.code, "title", r.title, "reason", why);
        }
        audit(admin, "DELETED", r.id, r.ownerId, why);
        db.save();
        return r;
    }

    /** A required free-text field that must contain letters or numbers. */
    private static String text(Map<String, Object> body, String field) {
        return Validator.meaningful(Validator.required(Validator.cleanText(Json.str(body, field)), field), field);
    }

    /** Every report one user submitted, newest first (screen 59, "Reports by user"). */
    public List<Report> reportsBy(long userId) {
        db.userById(userId).orElseThrow(() -> ApiException.notFound("That account could not be found."));
        return db.reports.stream().filter(r -> r.ownerId == userId)
                .sorted(Comparator.comparingLong((Report r) -> r.createdAt).reversed()).toList();
    }

    public List<Official> officials() {
        return db.officials.stream().sorted(Comparator.comparing(o -> o.name.toLowerCase())).toList();
    }

    public Official addOfficial(User admin, String name, String position, String description) {
        String n = Validator.required(Validator.cleanText(name), "name");
        String p = Validator.required(Validator.cleanText(position), "position");
        String d = Validator.cleanText(description);
        Validator.maxLength(n, 80, "name", "Name");
        Validator.maxLength(p, 80, "position", "Position");
        Validator.maxLength(d, 160, "description", "Description");
        profanity.check(n + " " + p + " " + (d == null ? "" : d), "name", "official's details");
        Official o = new Official();
        o.id = db.newOfficialId();
        o.name = n;
        o.position = p;
        o.description = d == null ? "" : d;
        db.officials.add(o);
        audit(admin, "OFFICIAL_ADDED", null, null, n + " (" + p + ")");
        db.save();
        return o;
    }

    public User setSuspended(User admin, long userId, boolean suspended) {
        User u = db.userById(userId).orElseThrow(() -> ApiException.notFound("That account could not be found."));
        if (u.isAdmin()) throw ApiException.badRequest("CANNOT_SUSPEND_ADMIN", "Admin accounts cannot be suspended.", null);
        if (u.suspended != suspended) audit(admin, suspended ? "BLOCKED" : "UNBLOCKED", null, u.id, null);
        u.suspended = suspended;
        db.save();
        return u;
    }
}
