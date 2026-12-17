package com.pinpoint.model;

import com.pinpoint.util.Json;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A geotagged hazard report ("pin"). */
public class Report {
    public long id;
    public String code;               // public reference, e.g. PP-1048
    public long ownerId;
    public Category category;
    public String title;
    public String description;
    public String locationText;
    public double lat;
    public double lng;
    public String photoFile;          // file name inside data/uploads, or null
    public boolean photoRemoved;      // admin removed the photo during image moderation
    public ReportStatus status = ReportStatus.PENDING;
    public Progress progress = Progress.OPEN;
    public long createdAt;            // aging starts here
    public long updatedAt;
    public long verifiedAt;
    public long resolvedAt;
    public Long resolvedByOfficialId;
    public String rejectReason;
    public long deletedAt;
    public boolean sample;            // seeded demo data
    public int views;                 // detail-page opens, shown on report cards
    public List<Long> taggedOfficialIds = new ArrayList<>();   // "Tag an official" on Drop Pin
    public List<ReportUpdate> updates = new ArrayList<>();
    public List<NewsLink> newsLinks = new ArrayList<>();
    public List<Proof> proofs = new ArrayList<>();             // officials' proof photos, oldest first

    public boolean isPublic() { return status == ReportStatus.VERIFIED; }

    /** The proof waiting for the admin, if any. */
    public Proof waitingProof() {
        for (Proof p : proofs) if (p.status == Proof.Status.SUBMITTED) return p;
        return null;
    }

    /** The approved proof behind a resolved report, if any (older demo data may have none). */
    public Proof approvedProof() {
        for (int i = proofs.size() - 1; i >= 0; i--) if (proofs.get(i).status == Proof.Status.APPROVED) return proofs.get(i);
        return null;
    }

    public Map<String, Object> toMap() {
        List<Object> ups = new ArrayList<>();
        for (ReportUpdate u : updates) ups.add(u.toMap());
        List<Object> links = new ArrayList<>();
        for (NewsLink n : newsLinks) links.add(n.toMap());
        List<Object> proofList = new ArrayList<>();
        for (Proof p : proofs) proofList.add(p.toMap());
        return Json.obj(
                "id", id, "code", code, "ownerId", ownerId, "category", category,
                "title", title, "description", description, "locationText", locationText,
                "lat", lat, "lng", lng, "photoFile", photoFile, "photoRemoved", photoRemoved,
                "status", status, "progress", progress,
                "createdAt", createdAt, "updatedAt", updatedAt, "verifiedAt", verifiedAt,
                "resolvedAt", resolvedAt, "resolvedByOfficialId", resolvedByOfficialId,
                "rejectReason", rejectReason, "deletedAt", deletedAt, "sample", sample, "views", views,
                "taggedOfficialIds", taggedOfficialIds,
                "updates", ups, "newsLinks", links, "proofs", proofList);
    }

    public static Report fromMap(Map<String, Object> m) {
        Report r = new Report();
        r.id = Json.lng(m, "id", 0);
        r.code = Json.str(m, "code");
        r.ownerId = Json.lng(m, "ownerId", 0);
        r.category = Category.parse(Json.str(m, "category"));
        r.title = Json.str(m, "title");
        r.description = Json.str(m, "description");
        r.locationText = Json.str(m, "locationText");
        r.lat = Json.dbl(m, "lat", 0);
        r.lng = Json.dbl(m, "lng", 0);
        r.photoFile = Json.str(m, "photoFile");
        r.photoRemoved = Json.bool(m, "photoRemoved", false);
        r.status = ReportStatus.valueOf(Json.str(m, "status"));
        r.progress = Progress.valueOf(Json.str(m, "progress"));
        r.createdAt = Json.lng(m, "createdAt", 0);
        r.updatedAt = Json.lng(m, "updatedAt", 0);
        r.verifiedAt = Json.lng(m, "verifiedAt", 0);
        r.resolvedAt = Json.lng(m, "resolvedAt", 0);
        Object official = m.get("resolvedByOfficialId");
        r.resolvedByOfficialId = official instanceof Number n ? n.longValue() : null;
        r.rejectReason = Json.str(m, "rejectReason");
        r.deletedAt = Json.lng(m, "deletedAt", 0);
        r.sample = Json.bool(m, "sample", false);
        r.views = (int) Json.lng(m, "views", 0);
        if (m.get("taggedOfficialIds") instanceof List<?> ids) {
            for (Object id : ids) if (id instanceof Number n) r.taggedOfficialIds.add(n.longValue());
        }
        for (Map<String, Object> u : Json.list(m, "updates")) r.updates.add(ReportUpdate.fromMap(u));
        for (Map<String, Object> n : Json.list(m, "newsLinks")) r.newsLinks.add(NewsLink.fromMap(n));
        for (Map<String, Object> p : Json.list(m, "proofs")) r.proofs.add(Proof.fromMap(p));
        return r;
    }
}
