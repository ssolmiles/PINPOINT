package com.pinpoint.service;

import com.pinpoint.db.Database;
import com.pinpoint.http.ApiException;
import com.pinpoint.model.NotificationType;
import com.pinpoint.model.Official;
import com.pinpoint.model.Progress;
import com.pinpoint.model.Proof;
import com.pinpoint.model.Report;
import com.pinpoint.model.ReportUpdate;
import com.pinpoint.model.User;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The officials' side: the reports tagged or assigned to a captain or office, starting work, and sending a
 * proof photo once the hazard is fixed. The admin then approves the proof (resolved) or not (not resolved).
 */
public class OfficialService {
    public static final int NOTE_MAX = 300;
    /** Task tabs, in the order the work goes. */
    public static final List<String> TABS = List.of("todo", "working", "review", "notResolved", "resolved");

    private final Database db;
    private final NotificationService notifications;
    private final ProfanityFilter profanity;
    private final ImageStore images;

    public OfficialService(Database db, NotificationService notifications, ProfanityFilter profanity, ImageStore images) {
        this.db = db;
        this.notifications = notifications;
        this.profanity = profanity;
        this.images = images;
    }

    public Official officialOf(User u) {
        if (u == null || u.officialId == null) throw ApiException.forbidden("Officials only.");
        if (u.suspended) throw ApiException.forbidden("This account is blocked. Contact the PINPOINT admin.");
        return db.officialById(u.officialId).orElseThrow(() -> ApiException.forbidden("Officials only."));
    }

    /** Where a task sits for the official: to do, working on it, waiting for the admin, not resolved, resolved. */
    public static String tab(Report r) {
        if (r.progress == Progress.RESOLVED) return "resolved";
        if (r.progress == Progress.NOT_RESOLVED) return "notResolved";
        if (r.waitingProof() != null) return "review";
        return r.progress == Progress.IN_PROGRESS ? "working" : "todo";
    }

    public record Tasks(Official official, String tab, List<Report> reports, Map<String, Long> counts) { }

    /** Verified reports tagged to this official. Open work is oldest first, so the longest-waiting hazard leads. */
    public Tasks tasks(User u, String tabRaw) {
        Official o = officialOf(u);
        List<Report> mine = db.reports.stream().filter(r -> r.isPublic() && r.taggedOfficialIds.contains(o.id)).toList();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String t : TABS) counts.put(t, mine.stream().filter(r -> tab(r).equals(t)).count());
        // With no tab asked for, open the first one that needs the official: new, sent back, then in progress.
        String tab = tabRaw != null && TABS.contains(tabRaw) ? tabRaw
                : Stream.of("todo", "notResolved", "working", "review").filter(t -> counts.get(t) > 0).findFirst().orElse("todo");
        Comparator<Report> order = switch (tab) {
            case "resolved" -> Comparator.comparingLong((Report r) -> r.resolvedAt).reversed();
            case "review", "notResolved" -> Comparator.comparingLong((Report r) -> r.updatedAt).reversed();
            default -> Comparator.comparingLong(r -> r.createdAt);
        };
        return new Tasks(o, tab, mine.stream().filter(r -> tab(r).equals(tab)).sorted(order).toList(), counts);
    }

    /** A report this official may work on: verified and tagged or assigned to them. */
    public Report task(User u, long id) {
        Official o = officialOf(u);
        Report r = db.reportById(id).filter(Report::isPublic)
                .orElseThrow(() -> ApiException.notFound("That task could not be found."));
        if (!r.taggedOfficialIds.contains(o.id)) throw ApiException.forbidden("This report is not assigned to you.");
        return r;
    }

    private String note(String raw, boolean required) {
        String note = Validator.cleanText(raw);
        if (required) Validator.meaningful(Validator.required(note, "note"), "note");
        if (note == null || note.isEmpty()) return null;
        Validator.maxLength(note, NOTE_MAX, "note", "Note");
        Validator.readable(note, "note");
        profanity.check(note, "note", "note");
        return note;
    }

    /** "Start work": the pin turns yellow and the reporter is told. */
    public Report start(User u, long id, String rawNote) {
        Report r = task(u, id);
        Official o = officialOf(u);
        if (r.progress == Progress.RESOLVED) throw ApiException.badRequest("ALREADY_RESOLVED", "This report is already resolved.", null);
        if (r.progress == Progress.IN_PROGRESS) return r;
        String note = note(rawNote, false);
        long now = System.currentTimeMillis();
        r.progress = Progress.IN_PROGRESS;
        r.updatedAt = now;
        r.updates.add(new ReportUpdate(now, "PROGRESS", "Work started by " + o.name + "." + (note == null ? "" : " Note: " + note)));
        notifications.notify(r.ownerId, u.id, NotificationType.PROGRESS, r.id, true, "workStarted", "official", o.name, "code", r.code);
        for (User admin : db.admins()) {
            notifications.notify(admin.id, u.id, NotificationType.PROGRESS, r.id, false, "workStartedAdmin", "official", o.name, "code", r.code);
        }
        db.log(u, "WORK_STARTED", r.id, r.ownerId, note);
        db.save();
        return r;
    }

    /** "Upload proof": a photo of the fixed hazard and a short note, sent to the admin for review. */
    public Report submitProof(User u, long id, String photo, String rawNote) {
        Report r = task(u, id);
        Official o = officialOf(u);
        if (r.progress == Progress.RESOLVED) throw ApiException.badRequest("ALREADY_RESOLVED", "This report is already resolved.", null);
        if (r.waitingProof() != null) {
            throw new ApiException(409, "PROOF_WAITING", "Your proof is already waiting for the admin's review.", null);
        }
        String note = note(rawNote, true);
        if (photo == null || photo.isBlank()) throw Validator.empty("photo");
        String file = images.saveDataUrl(photo);   // last, so a bad form does not store files

        long now = System.currentTimeMillis();
        Proof p = new Proof();
        p.id = db.newProofId();
        p.officialId = o.id;
        p.userId = u.id;
        p.photoFile = file;
        p.note = note;
        p.submittedAt = now;
        r.proofs.add(p);
        r.progress = Progress.IN_PROGRESS;
        r.updatedAt = now;
        r.updates.add(new ReportUpdate(now, "PROOF", "Proof of repair sent by " + o.name + " for review."));
        for (User admin : db.admins()) {
            notifications.notify(admin.id, u.id, NotificationType.PROOF, r.id, false, "proofSubmitted",
                    "official", o.name, "code", r.code);
        }
        db.log(u, "PROOF_SENT", r.id, r.ownerId, note);
        db.save();
        return r;
    }
}
