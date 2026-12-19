package com.pinpoint.api;

import com.pinpoint.config.AppConfig;
import com.pinpoint.db.Database;
import com.pinpoint.model.Comment;
import com.pinpoint.model.HazardLevel;
import com.pinpoint.model.NewsLink;
import com.pinpoint.model.Notification;
import com.pinpoint.model.Official;
import com.pinpoint.model.Progress;
import com.pinpoint.model.Proof;
import com.pinpoint.model.ReactionType;
import com.pinpoint.model.Report;
import com.pinpoint.model.ReportStatus;
import com.pinpoint.model.ReportUpdate;
import com.pinpoint.model.User;
import com.pinpoint.service.AdminService;
import com.pinpoint.service.Hazard;
import com.pinpoint.service.InteractionService;
import com.pinpoint.service.LeaderboardService;
import com.pinpoint.service.Messages;
import com.pinpoint.service.Places;
import com.pinpoint.service.ReportService;
import com.pinpoint.util.Json;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns model objects into the JSON the browser sees. Private fields (password hashes, other users'
 * emails, home coordinates) never leave the server.
 */
public class Views {
    private final Database db;
    private final AppConfig config;
    private final InteractionService interactions;

    public Views(Database db, AppConfig config, InteractionService interactions) {
        this.db = db;
        this.config = config;
        this.interactions = interactions;
    }

    public Map<String, Object> me(User u, long unread) {
        Official o = u.isOfficial() ? db.officialById(u.officialId).orElse(null) : null;
        return Json.obj(
                "id", u.id, "email", u.email, "name", u.fullName(), "username", u.publicName(), "displayName", u.shownName(), "handle", u.handle(),
                "address", u.address,
                "street", Places.streetOf(u.address), "barangay", o != null ? o.barangay : Places.barangayOf(u.address),
                "role", u.role, "isAdmin", u.isAdmin(), "isOfficial", o != null, "isResident", u.isResident(),
                "official", o == null ? null : o.toMap(),
                "language", u.language, "theme", u.theme, "suspended", u.suspended,
                "createdAt", u.createdAt, "unread", unread);
    }

    /** Approved proof is public; proof still in review, or declined, is for the admin and the official who sent it. */
    public static boolean canSeeProof(User viewer, Report r, Proof p) {
        if (viewer == null) return false;
        if (viewer.isAdmin()) return true;
        if (viewer.officialId != null && viewer.officialId == p.officialId) return true;
        return p.status == Proof.Status.APPROVED && r.isPublic();
    }

    private Map<String, Object> proof(Proof p) {
        return Json.obj("id", p.id, "officialId", p.officialId,
                "official", db.officialById(p.officialId).map(o -> o.name).orElse("Former official"),
                "photoUrl", p.photoFile == null ? null : "/uploads/" + p.photoFile, "note", p.note,
                "submittedAt", p.submittedAt, "status", p.status, "reviewedAt", p.reviewedAt, "reviewNote", p.reviewNote,
                "sample", p.sample);
    }

    /** Public name: the display name (or the username for older accounts), never the email or address. */
    public String displayName(long userId) {
        return db.userById(userId).map(User::shownName).orElse("Former member");
    }

    /** "@username" shown next to a resident's display name. */
    public String handle(long userId) {
        return db.userById(userId).map(User::handle).orElse(null);
    }

    private List<Object> tagged(Report r) {
        List<Object> out = new ArrayList<>();
        for (long id : r.taggedOfficialIds) {
            db.officialById(id).ifPresent(o -> out.add(Json.obj("id", o.id, "name", o.name, "barangay", o.barangay)));
        }
        return out;
    }

    public Map<String, Object> report(Report r, User viewer, boolean detail) {
        long now = System.currentTimeMillis();
        boolean manage = ReportService.canManage(viewer, r);
        HazardLevel level = Hazard.level(r, now, config.longUnresolvedDays);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.id);
        m.put("code", r.code);
        m.put("category", r.category);
        m.put("categoryLabel", r.category.label);
        m.put("title", r.title);
        m.put("description", r.description);
        m.put("locationText", r.locationText);
        m.put("street", Places.streetOf(r.locationText));
        m.put("barangay", Places.barangayOf(r.locationText));
        m.put("lat", r.lat);
        m.put("lng", r.lng);
        boolean showPhoto = r.photoFile != null && !r.photoRemoved && (r.isPublic() || manage);
        m.put("photoUrl", showPhoto ? "/uploads/" + r.photoFile : null);
        m.put("photoRemoved", r.photoRemoved);
        m.put("status", r.status);
        m.put("statusLabel", r.status.label);
        m.put("stage", AdminService.stage(r));
        m.put("progress", r.progress);
        m.put("progressLabel", r.progress.label);
        m.put("level", level);
        m.put("levelLabel", level.label);
        m.put("color", level.color);
        m.put("ageDays", Hazard.ageDays(r, now));
        m.put("createdAt", r.createdAt);
        m.put("updatedAt", r.updatedAt);
        m.put("verifiedAt", r.verifiedAt);
        m.put("resolvedAt", r.resolvedAt);
        m.put("resolvedBy", r.resolvedByOfficialId == null ? null
                : db.officialById(r.resolvedByOfficialId).map(Official::toMap).orElse(null));
        m.put("sample", r.sample);
        m.put("isOwner", viewer != null && viewer.id == r.ownerId);
        // Only the reporter edits a report (QA, Josh: the admin must not edit it); the admin may still delete it.
        m.put("canEdit", viewer != null && viewer.id == r.ownerId && r.status != ReportStatus.DELETED
                && r.progress != Progress.IN_PROGRESS && r.progress != Progress.RESOLVED);
        // After verification the officials on a report are fixed (QA, Josh); the edit form shows them read-only.
        m.put("officialsLocked", r.status == ReportStatus.VERIFIED || r.progress != Progress.OPEN
                || r.updates.stream().anyMatch(u -> "VERIFIED".equals(u.kind)));
        m.put("canDelete", manage && r.status != ReportStatus.DELETED);
        m.put("reporter", displayName(r.ownerId));
        m.put("reporterHandle", handle(r.ownerId));
        m.put("views", r.views);
        m.put("tagged", tagged(r));
        m.put("assignedToMe", viewer != null && viewer.officialId != null && r.taggedOfficialIds.contains(viewer.officialId));
        Proof waiting = r.waitingProof();
        m.put("proofWaiting", waiting != null && canSeeProof(viewer, r, waiting));
        Proof approved = r.progress == Progress.RESOLVED ? r.approvedProof() : null;
        m.put("afterPhotoUrl", approved == null || approved.photoFile == null ? null : "/uploads/" + approved.photoFile);
        if (r.progress == Progress.NOT_RESOLVED) {
            ReportUpdate why = null;
            for (ReportUpdate u : r.updates) if ("NOT_RESOLVED".equals(u.kind)) why = u;
            m.put("notResolvedReason", why == null ? null : why.text.replaceFirst("^Not resolved: ", ""));
        }
        if (r.status == ReportStatus.DELETED) m.put("deletedAt", r.deletedAt);
        if (viewer != null && viewer.isAdmin()) {
            m.put("ownerId", r.ownerId);
            m.put("reporterName", displayName(r.ownerId));
        }
        if (manage && r.rejectReason != null) m.put("rejectReason", r.rejectReason);

        Map<String, Object> counts = new LinkedHashMap<>();
        for (ReactionType t : ReactionType.values()) counts.put(t.name(), 0);
        List<String> mine = new ArrayList<>();
        db.reactions.stream().filter(x -> x.reportId == r.id).forEach(x -> {
            counts.merge(x.type.name(), 1, (a, b) -> ((Integer) a) + ((Integer) b));
            if (viewer != null && x.userId == viewer.id) mine.add(x.type.name());
        });
        m.put("reactions", counts);
        m.put("myReactions", mine);
        List<Comment> comments = interactions.comments(r.id);
        m.put("commentCount", comments.size());
        m.put("newsCount", r.newsLinks.size());
        if (!r.updates.isEmpty()) m.put("latestUpdate", r.updates.get(r.updates.size() - 1).toMap());

        if (detail) {
            List<Object> cs = new ArrayList<>();
            for (Comment c : comments) {
                boolean own = viewer != null && c.userId == viewer.id;
                cs.add(Json.obj("id", c.id, "text", c.text, "createdAt", c.createdAt,
                        "author", displayName(c.userId), "authorHandle", handle(c.userId), "mine", own,
                        "canDelete", own || (viewer != null && viewer.isAdmin())));
            }
            m.put("comments", cs);
            List<Object> ups = new ArrayList<>();
            for (ReportUpdate u : r.updates) ups.add(u.toMap());
            m.put("updates", ups);
            List<Object> links = new ArrayList<>();
            for (NewsLink n : r.newsLinks) {
                links.add(Json.obj("id", n.id, "url", n.url, "title", n.title, "addedAt", n.addedAt,
                        "addedBy", displayName(n.addedBy),
                        "canRemove", viewer != null && (viewer.isAdmin() || viewer.id == n.addedBy)));
            }
            m.put("newsLinks", links);
            List<Object> proofs = new ArrayList<>();
            for (Proof p : r.proofs) if (canSeeProof(viewer, r, p)) proofs.add(proof(p));
            m.put("proofs", proofs);
        }
        return m;
    }

    public List<Object> reports(List<Report> list, User viewer) {
        List<Object> out = new ArrayList<>();
        for (Report r : list) out.add(report(r, viewer, false));
        return out;
    }

    /** Lightweight map-pin shape. */
    public Map<String, Object> pin(Report r) {
        long now = System.currentTimeMillis();
        HazardLevel level = Hazard.level(r, now, config.longUnresolvedDays);
        return Json.obj("id", r.id, "code", r.code, "title", r.title, "lat", r.lat, "lng", r.lng,
                "level", level, "color", level.color, "ageDays", Hazard.ageDays(r, now),
                "categoryLabel", r.category.label, "locationText", r.locationText,
                "barangay", Places.barangayOf(r.locationText));
    }

    /** Screens 52/53: an official's overview with resolved and pending report lists. */
    public Map<String, Object> official(LeaderboardService.OfficialRecord rec, User viewer) {
        return Json.obj("official", rec.official().toMap(), "rank", rec.rank(), "badge", rec.badge(),
                "period", rec.period(), "from", rec.range().fromDate(), "to", rec.range().toDate(),
                "resolved", reports(rec.resolved(), viewer), "pending", reports(rec.pending(), viewer));
    }

    public Map<String, Object> notification(Notification n, User reader) {
        String code = db.reportById(n.reportId).map(r -> r.code).orElse(null);
        String message = n.messageKey == null ? n.message
                : Messages.text(reader.language, n.messageKey, n.values.toArray(String[]::new));
        return Json.obj("id", n.id, "type", n.type, "reportId", n.reportId, "reportCode", code,
                "message", message, "createdAt", n.createdAt, "read", n.read);
    }
}
