package com.pinpoint.service;

import com.pinpoint.config.AppConfig;
import com.pinpoint.db.Database;
import com.pinpoint.http.ApiException;
import com.pinpoint.model.Category;
import com.pinpoint.model.NotificationType;
import com.pinpoint.model.Progress;
import com.pinpoint.model.Report;
import com.pinpoint.model.ReportStatus;
import com.pinpoint.model.ReportUpdate;
import com.pinpoint.model.User;
import com.pinpoint.util.Json;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Modules B, C, E and I: home map data, Drop Pin reporting, search and report modification.
 */
public class ReportService {
    public static final int TITLE_MAX = 60;
    public static final int DESCRIPTION_MIN = 10;
    public static final int DESCRIPTION_MAX = 500;
    public static final int LOCATION_MAX = 120;

    private final Database db;
    private final AppConfig config;
    private final ProfanityFilter profanity;
    private final ImageStore images;
    private final NotificationService notifications;

    public ReportService(Database db, AppConfig config, ProfanityFilter profanity, ImageStore images,
                         NotificationService notifications) {
        this.db = db;
        this.config = config;
        this.profanity = profanity;
        this.images = images;
        this.notifications = notifications;
    }

    // ------------------------------------------------------------------ visibility rules

    public static boolean canManage(User viewer, Report r) {
        return viewer != null && (viewer.isAdmin() || viewer.id == r.ownerId);
    }

    /** Verified reports are public; pending, rejected and deleted ones are visible to the owner and admins only. */
    public Report getVisible(User viewer, long id) {
        Report r = db.reportById(id).orElseThrow(() -> ApiException.notFound("That report could not be found."));
        if (r.isPublic() || canManage(viewer, r)) return r;
        throw ApiException.notFound("That report could not be found.");
    }

    /** Opens a report's detail page: counts a view when someone other than the reporter looks at a public report. */
    public Report open(User viewer, long id) {
        Report r = getVisible(viewer, id);
        if (r.isPublic() && viewer.id != r.ownerId) r.views++;   // saved with the next write; a lost view is harmless
        return r;
    }

    // ------------------------------------------------------------------ Drop Pin (create / edit / delete)

    private record Fields(Category category, String title, String description, String location, double lat, double lng,
                          List<Long> officials) { }

    /**
     * The report location: a typed street plus a barangay chosen from the list (QA: dropdown with typing).
     * Saved as "street, Brgy. X" so every screen shows the same barangay.
     */
    static String location(Map<String, Object> body) {
        String street = Validator.cleanText(Json.str(body, "street"));
        Validator.meaningful(Validator.required(street, "street"), "street");
        String barangay = Places.requireBarangay(Json.str(body, "barangay"));
        String location = Places.compose(street, barangay);
        Validator.maxLength(location, LOCATION_MAX, "street", "Location");
        return location;
    }

    private Fields validate(User user, Map<String, Object> body) {
        // Checked in Drop Pin's order, so the first problem from the top is the one reported: pin, then street.
        Double lat = Json.dblOrNull(body, "lat");
        Double lng = Json.dblOrNull(body, "lng");
        Validator.coordinates(lat, lng);
        Barangays.get().check(lat, lng, null);          // the pin is in San Pedro (QA, Josh: accurate pinning)
        String location = location(body);
        // …and the barangay chosen is the one the pin is in, or a neighbour across a border it is close to.
        Barangays.get().check(lat, lng, Places.requireBarangay(Json.str(body, "barangay")));
        String description = Validator.cleanText(Json.str(body, "description"));
        Validator.meaningful(Validator.required(description, "description"), "description");
        Validator.minLength(description, DESCRIPTION_MIN, "description", "Description");
        Validator.readable(description, "description");
        Category category = Category.parse(Validator.required(Json.str(body, "category"), "category"));
        if (category == null) throw ApiException.badRequest("INVALID_CATEGORY", "Choose a hazard type.", "category");

        // Drop Pin has no title field: the hazard type names the pin, or the resident's own words for "Other".
        String title = Validator.cleanText(Json.str(body, "title"));
        if (category == Category.OTHER) {
            title = Validator.cleanText(Json.str(body, "customHazard"));
            Validator.meaningful(Validator.required(title, "customHazard"), "customHazard");
            Validator.maxLength(title, TITLE_MAX, "customHazard", "Hazard name");
            Validator.readable(title, "customHazard");
        } else if (title == null || title.isEmpty()) {
            title = category.label(user.language);
        }
        Validator.meaningful(title, "title");
        Validator.maxLength(title, TITLE_MAX, "title", "Title");
        Validator.maxLength(description, DESCRIPTION_MAX, "description", "Description");

        profanity.check(location, "street", "location");
        profanity.check(title, "title", "title");
        profanity.check(description, "description", "description");
        return new Fields(category, title, description, location, lat, lng, officials(body));
    }

    /** "Tag an official": ids must name known officials; duplicates are dropped. */
    private List<Long> officials(Map<String, Object> body) {
        List<Long> ids = new ArrayList<>();
        if (body.get("officials") instanceof List<?> list) {
            for (Object o : list) {
                if (!(o instanceof Number n)) continue;
                long id = n.longValue();
                if (db.officialById(id).isEmpty()) {
                    throw ApiException.badRequest("INVALID_OFFICIAL", "Choose an official from the list.", "officials");
                }
                if (!ids.contains(id)) ids.add(id);
            }
        }
        return ids;
    }

    public Report create(User user, Map<String, Object> body) {
        if (!user.isResident()) {
            throw ApiException.forbidden("Admin and official accounts see the map in view mode and cannot drop pins.");
        }
        checkEligibleToSubmit(user);
        Fields f = validate(user, body);
        checkNotResubmitted(user, f);
        String photo = Json.str(body, "photo");
        if (photo == null || photo.isBlank()) throw Validator.empty("photo");
        // Duplicates are checked once the form itself is valid, so the resident fixes their own mistakes first.
        if (!Json.bool(body, "confirmDuplicate", false)) {
            List<Map<String, Object>> near = similarFor(user, f.category().name(), f.lat(), f.lng());
            if (!near.isEmpty()) {
                throw new ApiException(409, "POSSIBLE_DUPLICATE",
                        "This hazard may already be reported here. Check the open report nearby before sending a new one.", null)
                        .withDetails(near);
            }
        }
        String photoFile = images.saveDataUrl(photo);   // validated last, so a bad form does not store files

        long now = System.currentTimeMillis();
        Report r = new Report();
        r.id = db.newReportId();
        r.code = db.newReportCode();
        r.ownerId = user.id;
        apply(r, f);
        r.photoFile = photoFile;
        r.status = ReportStatus.PENDING;
        r.progress = Progress.OPEN;
        r.createdAt = now;
        r.updatedAt = now;
        r.updates.add(new ReportUpdate(now, "SUBMITTED", "Report submitted and waiting for review."));
        db.reports.add(r);
        db.log(user, "REPORT_SUBMITTED", r.id, null, r.title);
        // The admin sees new reports in the Pending queue straight away.
        for (User admin : db.admins()) {
            notifications.notify(admin.id, user.id, NotificationType.EDITED, r.id, false,
                    "newReport", "user", user.publicName(), "code", r.code, "title", r.title);
        }
        db.save();
        return r;
    }

    /** Edits are re-validated and send the report back to "pending" for re-verification. */
    public Report update(User user, long id, Map<String, Object> body) {
        Report r = db.reportById(id).orElseThrow(() -> ApiException.notFound("That report could not be found."));
        // QA (Josh): only the reporter edits a report; admins can verify, reject or delete it but not change it.
        if (user == null || user.id != r.ownerId) throw ApiException.forbidden("Only the person who reported this can edit it.");
        if (r.status == ReportStatus.DELETED) throw ApiException.badRequest("DELETED", "This report was deleted.", null);
        if (r.progress == Progress.IN_PROGRESS || r.progress == Progress.RESOLVED) {
            throw ApiException.conflict("EDIT_LOCKED", r.progress == Progress.RESOLVED
                    ? "This report is resolved, so it can no longer be edited. Add a comment instead."
                    : "An official is already working on this report, so it can no longer be edited. Add a comment instead.");
        }
        checkEligibleToSubmit(user);
        // Once a report has been verified, the officials on it (tagged or assigned) stay as they are.
        boolean keepOfficials = r.status == ReportStatus.VERIFIED || r.progress != Progress.OPEN
                || r.updates.stream().anyMatch(u -> "VERIFIED".equals(u.kind));
        List<Long> officials = new ArrayList<>(r.taggedOfficialIds);
        Fields f = validate(user, body);
        String photo = Json.str(body, "photo");
        String newPhoto = (photo != null && !photo.isBlank()) ? images.saveDataUrl(photo) : null;

        long now = System.currentTimeMillis();
        apply(r, f);
        if (keepOfficials) r.taggedOfficialIds = officials;
        if (newPhoto != null) {
            images.delete(r.photoFile);
            r.photoFile = newPhoto;
            r.photoRemoved = false;
        }
        r.status = ReportStatus.PENDING;
        r.verifiedAt = 0;
        r.rejectReason = null;
        r.updatedAt = now;
        r.updates.add(new ReportUpdate(now, "EDITED", "Report edited and sent back for review."));
        // The admin re-checks it, and any official it is tagged to sees the change.
        for (User admin : db.admins()) {
            notifications.notify(admin.id, user.id, NotificationType.EDITED, r.id, false,
                    "reportEdited", "user", user.publicName(), "code", r.code, "title", r.title);
        }
        for (User o : db.accountsOf(r.taggedOfficialIds)) {
            notifications.notify(o.id, user.id, NotificationType.EDITED, r.id, false,
                    "reportEdited", "user", user.publicName(), "code", r.code, "title", r.title);
        }
        db.log(user, "REPORT_EDITED", r.id, null, r.title);
        db.save();
        return r;
    }

    /** Soft delete: the row stays in the database with status DELETED, and the owner's inbox is updated. */
    public Report delete(User user, long id) {
        Report r = db.reportById(id).orElseThrow(() -> ApiException.notFound("That report could not be found."));
        if (!canManage(user, r)) throw ApiException.forbidden("Only the person who reported this, or an admin, can delete it.");
        if (r.status == ReportStatus.DELETED) return r;
        long now = System.currentTimeMillis();
        r.status = ReportStatus.DELETED;
        r.deletedAt = now;
        r.updatedAt = now;
        r.updates.add(new ReportUpdate(now, "DELETED", user.id == r.ownerId
                ? "Deleted by the reporter." : "Removed by a moderator."));
        boolean own = user.id == r.ownerId;
        notifications.notify(r.ownerId, user.id, NotificationType.DELETED, r.id, true,
                own ? "deletedByYou" : "deletedByModerator", "code", r.code, "title", r.title, "reason", "—");
        if (own) {
            for (User o : db.accountsOf(r.taggedOfficialIds)) {
                notifications.notify(o.id, user.id, NotificationType.DELETED, r.id, false,
                        "deletedByOwner", "user", user.publicName(), "code", r.code, "title", r.title);
            }
        }
        db.log(user, own ? "REPORT_DELETED" : "DELETED", r.id, own ? null : r.ownerId, r.title);
        db.save();
        return r;
    }

    private static void apply(Report r, Fields f) {
        r.category = f.category;
        r.title = f.title;
        r.description = f.description;
        r.locationText = f.location;
        r.lat = f.lat;
        r.lng = f.lng;
        r.taggedOfficialIds = new ArrayList<>(f.officials);
    }

    /** First half of the Verification Protocol: is this account allowed to submit right now? */
    private void checkEligibleToSubmit(User user) {
        if (user.suspended) {
            throw ApiException.forbidden("Your account is suspended from submitting reports. Contact the PINPOINT admin.");
        }
        long since = System.currentTimeMillis() - Hazard.DAY_MS;
        long today = db.reports.stream().filter(r -> r.ownerId == user.id && r.createdAt >= since).count();
        if (today >= config.maxReportsPerDay) {
            throw new ApiException(429, "DAILY_LIMIT",
                    "You've reached today's limit of " + config.maxReportsPerDay + " reports. Please try again tomorrow.");
        }
    }

    // ------------------------------------------------------------------ duplicates (QA: identify or handle duplicate reports)

    /** Reports this close, of the same hazard type, are treated as the same incident. */
    public static final double DUPLICATE_RADIUS_M = 60;
    private static final long DUPLICATE_WINDOW_MS = 60 * Hazard.DAY_MS;

    public static double distanceM(double lat1, double lng1, double lat2, double lng2) {
        double r = 6_371_000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /**
     * Open reports (pending, or verified and not yet resolved) of the same hazard type near a point,
     * nearest first. Rejected, deleted and resolved reports never count.
     */
    public List<Report> similar(Category category, double lat, double lng, Long excludeId) {
        long since = System.currentTimeMillis() - DUPLICATE_WINDOW_MS;
        return db.reports.stream()
                .filter(r -> excludeId == null || r.id != excludeId)
                .filter(r -> r.category == category && r.createdAt >= since)
                .filter(r -> r.status == ReportStatus.PENDING || (r.status == ReportStatus.VERIFIED && r.progress != Progress.RESOLVED))
                .filter(r -> distanceM(lat, lng, r.lat, r.lng) <= DUPLICATE_RADIUS_M)
                .sorted(Comparator.comparingDouble(r -> distanceM(lat, lng, r.lat, r.lng)))
                .toList();
    }

    /** Drop Pin asks before submitting: is this hazard already reported here? */
    public List<Map<String, Object>> similarFor(User user, String categoryRaw, Double lat, Double lng) {
        Validator.coordinates(lat, lng);
        Category category = Category.parse(categoryRaw);
        if (category == null) return List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Report r : similar(category, lat, lng, null)) {
            long meters = Math.round(distanceM(lat, lng, r.lat, r.lng));
            if (r.isPublic() || canManage(user, r)) {
                out.add(Json.obj("id", r.id, "code", r.code, "title", r.title, "locationText", r.locationText,
                        "status", r.status, "mine", r.ownerId == user.id, "meters", meters));
            } else {
                // Someone else's report still in review is private: say it exists, never what it says.
                out.add(Json.obj("id", null, "status", r.status, "mine", false, "meters", meters));
            }
        }
        return out;
    }

    /** Stops the same pin being sent twice (double tap, retry after a slow connection). */
    private void checkNotResubmitted(User user, Fields f) {
        long since = System.currentTimeMillis() - 10 * 60 * 1000;
        boolean again = db.reports.stream().anyMatch(r -> r.ownerId == user.id && r.createdAt >= since
                && r.status != ReportStatus.DELETED && r.category == f.category()
                && distanceM(f.lat(), f.lng(), r.lat, r.lng) <= 25);
        if (again) {
            throw new ApiException(409, "DUPLICATE_SUBMISSION",
                    "You already reported this hazard here a few minutes ago. Check My Reports.", null);
        }
    }

    // ------------------------------------------------------------------ lists

    public List<Report> mine(User user) {
        return db.reports.stream().filter(r -> r.ownerId == user.id)
                .sorted(Comparator.comparingLong((Report r) -> r.createdAt).reversed()).toList();
    }

    public List<Report> publicReports() {
        return db.reports.stream().filter(Report::isPublic).toList();
    }

    /** Newest activity first: a report comes back to the top of the feed when it is resolved (QA: post resolved issues). */
    public static long feedTime(Report r) {
        return Math.max(Math.max(r.verifiedAt, r.createdAt), r.progress == Progress.RESOLVED ? r.resolvedAt : 0);
    }

    /** Verified Reports Feed, newest first, with optional category and colour filters. */
    public List<Report> feed(String category, String level) {
        long now = System.currentTimeMillis();
        Category cat = Category.parse(category);
        return publicReports().stream()
                .filter(r -> cat == null || r.category == cat)
                .filter(r -> level == null || level.isBlank()
                        || Hazard.level(r, now, config.longUnresolvedDays).name().equalsIgnoreCase(level))
                .sorted(Comparator.comparingLong(ReportService::feedTime).reversed())
                .toList();
    }

    // ------------------------------------------------------------------ Module E: search and discovery

    public List<Report> search(User user, String rawQuery) {
        String q = Validator.cleanText(rawQuery == null ? "" : rawQuery.replace('\n', ' '));
        if (q.isEmpty()) {
            throw ApiException.badRequest("EMPTY_FIELDS", "Please enter a hazard, location, or report ID before searching.", "q");
        }
        if (q.length() < 2) throw ApiException.badRequest("TOO_SHORT", "Type at least 2 characters.", "q");
        if (q.length() > 100) throw ApiException.badRequest("TOO_LONG", "Searches can be up to 100 characters.", "q");

        logRecent(user, q);
        String[] terms = q.toLowerCase(Locale.ROOT).split("\\s+");
        long now = System.currentTimeMillis();
        List<Report> results = new ArrayList<>();
        for (Report r : publicReports()) {
            String hay = (r.code + " " + r.title + " " + r.description + " " + r.locationText + " "
                    + r.category.label + " " + r.category.labelFil + " " + r.category.name() + " "
                    + Hazard.level(r, now, config.longUnresolvedDays).label).toLowerCase(Locale.ROOT);
            boolean all = true;
            for (String t : terms) {
                if (!hay.contains(t)) {
                    all = false;
                    break;
                }
            }
            if (all) results.add(r);
        }
        results.sort(Comparator.comparingLong((Report r) -> r.createdAt).reversed());
        return results;
    }

    private void logRecent(User user, String q) {
        user.recentSearches.removeIf(s -> s.equalsIgnoreCase(q));
        user.recentSearches.add(0, q);
        while (user.recentSearches.size() > 8) user.recentSearches.remove(user.recentSearches.size() - 1);
        db.save();
    }

    public void clearRecent(User user) {
        user.recentSearches.clear();
        db.save();
    }
}
