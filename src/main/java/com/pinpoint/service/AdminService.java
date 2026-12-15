package com.pinpoint.service;

import com.pinpoint.config.AppConfig;
import com.pinpoint.db.Database;
import com.pinpoint.http.ApiException;
import com.pinpoint.model.NotificationType;
import com.pinpoint.model.Official;
import com.pinpoint.model.Progress;
import com.pinpoint.model.Report;
import com.pinpoint.model.ReportStatus;
import com.pinpoint.model.ReportUpdate;
import com.pinpoint.model.User;
import com.pinpoint.util.Json;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Module H (Verification Protocol), admin image moderation, progress/resolution updates and officials.
 */
public class AdminService {
    private final Database db;
    private final AppConfig config;
    private final ImageStore images;
    private final NotificationService notifications;
    private final ProfanityFilter profanity;

    public AdminService(Database db, AppConfig config, ImageStore images, NotificationService notifications,
                        ProfanityFilter profanity) {
        this.db = db;
        this.config = config;
        this.images = images;
        this.notifications = notifications;
        this.profanity = profanity;
    }

    public List<Report> queue() {
        return db.reports.stream().filter(r -> r.status == ReportStatus.PENDING)
                .sorted(Comparator.comparingLong(r -> r.updatedAt)).toList();
    }

    /** The "Reviewed" tab: reports a moderator already verified or rejected, most recent first. */
    public List<Report> reviewed() {
        return db.reports.stream()
                .filter(r -> r.status == ReportStatus.REJECTED || (r.status == ReportStatus.VERIFIED && !r.sample))
                .sorted(Comparator.comparingLong((Report r) -> r.updatedAt).reversed()).limit(30).toList();
    }

    /** Step 1 of the protocol: is the submitter's account eligible? Shown to the moderator as a checklist. */
    public Map<String, Object> eligibility(Report r) {
        User owner = db.userById(r.ownerId).orElse(null);
        List<Object> checks = new ArrayList<>();
        long now = System.currentTimeMillis();
        boolean active = owner != null && !owner.suspended;
        long rejected = db.reports.stream().filter(x -> x.ownerId == r.ownerId && x.status == ReportStatus.REJECTED).count();
        long joinedDays = owner == null ? 0 : (now - owner.createdAt) / Hazard.DAY_MS;
        boolean photo = r.photoFile != null && !r.photoRemoved;
        checks.add(Json.obj("label", "Account active (not suspended)", "ok", active));
        checks.add(Json.obj("label", "Fewer than 3 rejected reports (has " + rejected + ")", "ok", rejected < 3));
        checks.add(Json.obj("label", "Photo evidence attached", "ok", photo || r.sample));
        checks.add(Json.obj("label", "Member for " + joinedDays + " day" + (joinedDays == 1 ? "" : "s"), "ok", true));
        boolean eligible = active && rejected < 3;
        return Json.obj("eligible", eligible, "checks", checks,
                "submitterId", owner == null ? null : owner.id,
                "submitterName", owner == null ? "Former member" : owner.fullName(),
                "submitterReports", db.reports.stream().filter(x -> x.ownerId == r.ownerId).count(),
                "submitterSuspended", owner != null && owner.suspended);
    }

    /** Step 2: evaluate the evidence and publish or reject. */
    public Report decide(User admin, long id, String decision, String reason, String note, boolean removePhoto) {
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
            if (removePhoto && r.photoFile != null) {
                images.delete(r.photoFile);
                r.photoRemoved = true;
            }
            r.status = ReportStatus.VERIFIED;
            r.verifiedAt = now;
            r.updatedAt = now;
            r.rejectReason = null;
            r.updates.add(new ReportUpdate(now, "VERIFIED", removePhoto
                    ? "Verified and published. The photo was removed to protect privacy."
                    : "Verified and published on the public map."));
            notifications.notify(r.ownerId, admin.id, NotificationType.VERIFIED, r.id,
                    "Your report " + r.code + " (" + r.title + ") was verified and is now on the public map.", true);
        } else if ("reject".equalsIgnoreCase(decision)) {
            String why = Validator.cleanText(reason);
            Validator.required(why, "reason");
            Validator.maxLength(why, 200, "reason", "Reason");
            String extra = Validator.maxLength(Validator.cleanText(note), 200, "note", "Note to reporter");
            boolean hasNote = extra != null && !extra.isEmpty();
            r.status = ReportStatus.REJECTED;
            r.rejectReason = why;
            r.updatedAt = now;
            r.updates.add(new ReportUpdate(now, "REJECTED", "Not approved: " + why));
            notifications.notify(r.ownerId, admin.id, NotificationType.REJECTED, r.id,
                    "Your report " + r.code + " was not approved: " + why + (hasNote ? " Note: " + extra : ""), true);
        } else {
            throw ApiException.badRequest("INVALID_DECISION", "Choose approve or reject.", "decision");
        }
        db.save();
        return r;
    }

    /** Marks a verified report open, in progress, or resolved (crediting a tagged official). */
    public Report setProgress(User admin, long id, String stateRaw, Long officialId, String note) {
        Report r = db.reportById(id).filter(Report::isPublic)
                .orElseThrow(() -> ApiException.notFound("Only verified reports can be updated."));
        Progress state;
        try {
            state = Progress.valueOf(String.valueOf(stateRaw).toUpperCase());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("INVALID_STATE", "Choose Open, In progress or Resolved.", "state");
        }
        String cleanNote = Validator.maxLength(Validator.cleanText(note), 200, "note", "Note");
        long now = System.currentTimeMillis();
        String text;
        if (state == Progress.RESOLVED) {
            if (officialId == null && !r.taggedOfficialIds.isEmpty()) officialId = r.taggedOfficialIds.get(0);
            if (officialId == null) {
                throw ApiException.badRequest("OFFICIAL_REQUIRED", "Tag the official or office that resolved it.", "officialId");
            }
            Official o = db.officialById(officialId)
                    .orElseThrow(() -> ApiException.badRequest("OFFICIAL_REQUIRED", "Choose an official from the list.", "officialId"));
            r.resolvedAt = now;
            r.resolvedByOfficialId = o.id;
            text = "Resolved. Credited to " + o.name + " (" + o.position + ").";
            notifications.notify(r.ownerId, admin.id, NotificationType.TAG, r.id,
                    o.name + " was tagged as resolving your report " + r.code + ".", true);
        } else {
            r.resolvedAt = 0;
            r.resolvedByOfficialId = null;
            text = state == Progress.IN_PROGRESS ? "Marked as in progress." : "Reopened.";
            notifications.notify(r.ownerId, admin.id, NotificationType.PROGRESS, r.id,
                    "Your report " + r.code + " is now: " + state.label + ".", true);
        }
        if (cleanNote != null && !cleanNote.isEmpty()) text += " Note: " + cleanNote;
        r.progress = state;
        r.updatedAt = now;
        r.updates.add(new ReportUpdate(now, state == Progress.RESOLVED ? "RESOLVED" : "PROGRESS", text));
        db.save();
        return r;
    }

    /** Admin edit (screen 60): corrects the text, sets the status and records why. The reporter is notified. */
    public Report edit(User admin, long id, Map<String, Object> body) {
        Report r = db.reportById(id).filter(x -> x.status != ReportStatus.DELETED)
                .orElseThrow(() -> ApiException.notFound("That report could not be found."));
        String title = Validator.required(Validator.cleanText(Json.str(body, "title")), "title");
        String location = Validator.required(Validator.cleanText(Json.str(body, "locationText")), "locationText");
        String description = Validator.required(Validator.cleanText(Json.str(body, "description")), "description");
        String reason = Validator.required(Validator.cleanText(Json.str(body, "reason")), "reason");
        Validator.maxLength(title, ReportService.TITLE_MAX, "title", "Title");
        Validator.maxLength(location, ReportService.LOCATION_MAX, "locationText", "Location");
        Validator.minLength(description, ReportService.DESCRIPTION_MIN, "description", "Description");
        Validator.maxLength(description, ReportService.DESCRIPTION_MAX, "description", "Description");
        Validator.maxLength(reason, 200, "reason", "Reason for edit");
        profanity.check(title + " " + location + " " + description + " " + reason, "description", "report");

        long now = System.currentTimeMillis();
        r.title = title;
        r.locationText = location;
        r.description = description;
        r.updatedAt = now;
        r.updates.add(new ReportUpdate(now, "EDITED", "Edited by a moderator: " + reason));
        notifications.notify(r.ownerId, admin.id, NotificationType.EDITED, r.id,
                "A moderator edited your report " + r.code + ". Reason: " + reason, true);
        String state = Json.str(body, "progress");
        if (r.isPublic() && state != null && !state.equalsIgnoreCase(r.progress.name())) {
            Object off = body.get("officialId");
            return setProgress(admin, id, state, off instanceof Number n ? n.longValue() : null, null);
        }
        db.save();
        return r;
    }

    /** Admin soft delete with a reason (screen 62). The record stays; the reporter gets a deleted-report notice. */
    public Report remove(User admin, long id, String reason) {
        Report r = db.reportById(id).orElseThrow(() -> ApiException.notFound("That report could not be found."));
        if (r.status == ReportStatus.DELETED) return r;
        String why = Validator.required(Validator.cleanText(reason), "reason");
        Validator.maxLength(why, 200, "reason", "Reason for deletion");
        long now = System.currentTimeMillis();
        r.status = ReportStatus.DELETED;
        r.deletedAt = now;
        r.updatedAt = now;
        r.updates.add(new ReportUpdate(now, "DELETED", "Removed by a moderator: " + why));
        notifications.notify(r.ownerId, admin.id, NotificationType.DELETED, r.id,
                "A moderator removed your report " + r.code + " (" + r.title + "). Reason: " + why, true);
        db.save();
        return r;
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

    public Official addOfficial(String name, String position, String description) {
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
        db.save();
        return o;
    }

    public User setSuspended(User admin, long userId, boolean suspended) {
        User u = db.userById(userId).orElseThrow(() -> ApiException.notFound("That account could not be found."));
        if (u.isAdmin()) throw ApiException.badRequest("CANNOT_SUSPEND_ADMIN", "Admin accounts cannot be suspended.", null);
        u.suspended = suspended;
        db.save();
        return u;
    }
}
