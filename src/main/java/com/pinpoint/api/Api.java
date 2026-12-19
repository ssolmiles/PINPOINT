package com.pinpoint.api;

import com.pinpoint.config.AppConfig;
import com.pinpoint.db.Database;
import com.pinpoint.http.ApiException;
import com.pinpoint.http.RawResponse;
import com.pinpoint.http.Request;
import com.pinpoint.http.Router;
import com.pinpoint.http.Router.Access;
import com.pinpoint.http.SessionStore;
import com.pinpoint.model.Category;
import com.pinpoint.model.Comment;
import com.pinpoint.model.Official;
import com.pinpoint.model.Proof;
import com.pinpoint.model.Report;
import com.pinpoint.model.User;
import com.pinpoint.service.AdminService;
import com.pinpoint.service.AuthService;
import com.pinpoint.service.Geocoder;
import com.pinpoint.service.ImageStore;
import com.pinpoint.service.InteractionService;
import com.pinpoint.service.LeaderboardService;
import com.pinpoint.service.Mailer;
import com.pinpoint.service.NotificationService;
import com.pinpoint.service.OfficialService;
import com.pinpoint.service.Places;
import com.pinpoint.service.ReportService;
import com.pinpoint.service.Validator;
import com.pinpoint.util.Json;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Registers every REST endpoint. Each handler is a few lines: read input, call a service, return a view. */
public class Api {
    private final Database db;
    private final AppConfig config;
    private final SessionStore sessions;
    private final AuthService auth;
    private final ReportService reports;
    private final InteractionService interactions;
    private final AdminService admin;
    private final LeaderboardService leaderboard;
    private final NotificationService notifications;
    private final ImageStore images;
    private final Views views;
    private final Mailer mailer;
    private final Geocoder geocoder;
    private final OfficialService officials;

    public Api(Database db, AppConfig config, SessionStore sessions, AuthService auth, ReportService reports,
               InteractionService interactions, AdminService admin, LeaderboardService leaderboard,
               NotificationService notifications, ImageStore images, Views views, Mailer mailer,
               Geocoder geocoder, OfficialService officials) {
        this.db = db;
        this.config = config;
        this.sessions = sessions;
        this.auth = auth;
        this.reports = reports;
        this.interactions = interactions;
        this.admin = admin;
        this.leaderboard = leaderboard;
        this.notifications = notifications;
        this.images = images;
        this.views = views;
        this.mailer = mailer;
        this.geocoder = geocoder;
        this.officials = officials;
    }

    public void register(Router r) {
        // ---------------------------------------------------------------- app info
        r.get("/api/config", Access.PUBLIC, req -> {
            List<Object> cats = new ArrayList<>();
            for (Category c : Category.values()) cats.add(Json.obj("value", c.name(), "label", c.label, "labelFil", c.labelFil));
            return Json.obj(
                    "areaName", config.areaName,
                    "map", Json.obj("lat", config.mapCenterLat, "lng", config.mapCenterLng, "zoom", config.mapDefaultZoom),
                    "longUnresolvedDays", config.longUnresolvedDays,
                    "serviceRadiusKm", config.serviceRadiusKm,
                    "barangays", Places.BARANGAYS,
                    "geocode", geocoder.enabled(),
                    "categories", cats,
                    "mailConfigured", mailer.configured(),
                    "limits", Json.obj("title", ReportService.TITLE_MAX, "descriptionMin", ReportService.DESCRIPTION_MIN,
                            "description", ReportService.DESCRIPTION_MAX, "location", ReportService.LOCATION_MAX,
                            "comment", InteractionService.COMMENT_MAX, "photoBytes", ImageStore.MAX_BYTES));
        });

        // ---------------------------------------------------------------- A. access and account management
        // Registration does not sign in: the design sends new members back to Start to log in.
        r.post("/api/auth/register", Access.PUBLIC, req -> {
            auth.register(req.bodyStr("displayName"), req.bodyStr("username"), req.bodyStr("email"), req.bodyStr("street"), req.bodyStr("barangay"),
                    req.bodyStr("password"), req.bodyStr("language"));
            return null;
        });
        r.post("/api/auth/login", Access.PUBLIC, req -> {
            User u = auth.login(req.bodyStr("email"), req.bodyStr("password"));
            startSession(req, u);
            return Json.obj("user", views.me(u, notifications.unreadCount(u)));
        });
        r.post("/api/auth/logout", Access.PUBLIC, req -> {
            if (req.user != null) {
                db.log(req.user, "SIGNED_OUT", null, null, null);
                db.save();
            }
            sessions.destroy(req.sessionToken);
            req.exchange.getResponseHeaders().add("Set-Cookie", SessionStore.clearCookieHeader());
            return null;
        });
        r.get("/api/auth/me", Access.PUBLIC, req ->
                Json.obj("user", req.user == null ? null : views.me(req.user, notifications.unreadCount(req.user))));
        r.post("/api/auth/forgot", Access.PUBLIC, req -> {
            auth.requestReset(req.bodyStr("email"));
            return Json.obj("message", "If that email has an account, we sent a 6-digit code to it.");
        });
        r.post("/api/auth/verify-code", Access.PUBLIC, req -> {
            auth.verifyCode(req.bodyStr("email"), req.bodyStr("code"));
            return null;
        });
        r.post("/api/auth/reset", Access.PUBLIC, req -> {
            auth.resetPassword(req.bodyStr("email"), req.bodyStr("code"), req.bodyStr("password"));
            return Json.obj("message", "Password updated. You can log in now.");
        });

        // ---------------------------------------------------------------- B. interactive homepage
        r.get("/api/map/pins", Access.USER, req -> {
            List<Object> pins = new ArrayList<>();
            for (Report rep : reports.publicReports()) pins.add(views.pin(rep));
            return Json.obj("pins", pins);
        });

        // Drop Pin auto-fill: street and barangay for the point placed on the map.
        r.get("/api/geocode/reverse", Access.USER, req -> {
            Double lat = parseCoord(req.query.get("lat"));
            Double lng = parseCoord(req.query.get("lng"));
            Validator.coordinates(lat, lng);
            return geocoder.reverse(lat, lng);
        });

        // ---------------------------------------------------------------- C/I. reports
        r.post("/api/reports", Access.USER, req -> {
            Report rep = reports.create(req.user, req.body());
            return Json.obj("report", views.report(rep, req.user, true));
        });
        r.get("/api/reports/mine", Access.USER, req -> Json.obj("reports", views.reports(reports.mine(req.user), req.user)));
        r.get("/api/reports/{id}", Access.USER, req ->
                Json.obj("report", views.report(reports.open(req.user, req.pathLong("id")), req.user, true)));
        r.put("/api/reports/{id}", Access.USER, req ->
                Json.obj("report", views.report(reports.update(req.user, req.pathLong("id"), req.body()), req.user, true)));
        r.delete("/api/reports/{id}", Access.USER, req ->
                Json.obj("report", views.report(reports.delete(req.user, req.pathLong("id")), req.user, true)));

        // ---------------------------------------------------------------- D. verified reports feed
        r.get("/api/feed", Access.USER, req ->
                Json.obj("reports", views.reports(reports.feed(req.query.get("category"), req.query.get("level")), req.user)));
        r.post("/api/reports/{id}/reactions", Access.USER, req -> {
            long id = req.pathLong("id");
            boolean on = interactions.toggleReaction(req.user, id, req.bodyStr("type"));
            return Json.obj("on", on, "report", views.report(reports.getVisible(req.user, id), req.user, false));
        });
        r.post("/api/reports/{id}/comments", Access.USER, req -> {
            Comment c = interactions.addComment(req.user, req.pathLong("id"), req.bodyStr("text"));
            return Json.obj("commentId", c.id);
        });
        r.delete("/api/comments/{id}", Access.USER, req -> {
            interactions.deleteComment(req.user, req.pathLong("id"));
            return null;
        });
        r.post("/api/reports/{id}/news", Access.USER, req -> {
            interactions.addNews(req.user, req.pathLong("id"), req.bodyStr("url"), req.bodyStr("title"));
            return null;
        });
        r.delete("/api/reports/{id}/news/{newsId}", Access.USER, req -> {
            interactions.removeNews(req.user, req.pathLong("id"), req.pathLong("newsId"));
            return null;
        });

        // ---------------------------------------------------------------- E. search
        r.get("/api/search", Access.USER, req -> {
            List<Report> found = reports.search(req.user, req.query.get("q"));
            return Json.obj("query", req.query.get("q").trim(), "results", views.reports(found, req.user),
                    "recent", req.user.recentSearches);
        });
        r.get("/api/search/recent", Access.USER, req -> Json.obj("recent", req.user.recentSearches));
        r.delete("/api/search/recent", Access.USER, req -> {
            reports.clearRecent(req.user);
            return null;
        });

        // ---------------------------------------------------------------- F. leaderboard
        r.get("/api/leaderboard", Access.USER, req -> leaderboard.top(req.query.get("board"), req.query.get("period"),
                req.query.get("from"), req.query.get("to"), req.user.isAdmin()));

        // ---------------------------------------------------------------- G. account dashboard
        r.get("/api/account/inbox", Access.USER, req -> {
            List<Object> items = new ArrayList<>();
            notifications.inbox(req.user).forEach(n -> items.add(views.notification(n, req.user)));
            return Json.obj("items", items, "unread", notifications.unreadCount(req.user));
        });
        r.post("/api/account/inbox/read-all", Access.USER, req -> {
            notifications.markAllRead(req.user);
            return null;
        });
        r.post("/api/account/inbox/{id}/read", Access.USER, req -> {
            notifications.markRead(req.user, req.pathLong("id"));
            return null;
        });
        r.put("/api/account/settings", Access.USER, req -> {
            updateSettings(req.user, req.body());
            return Json.obj("user", views.me(req.user, notifications.unreadCount(req.user)));
        });

        // ---------------------------------------------------------------- H. verification protocol (admin)
        // Admin Mode: dashboard counts, one list per status, user moderation and the activity log.
        r.get("/api/admin/summary", Access.ADMIN, req -> admin.summary(config.longUnresolvedDays));
        r.get("/api/admin/reports", Access.ADMIN, req ->
                Json.obj("reports", views.reports(admin.reports(req.query.get("status"), req.query.get("q")), req.user)));
        r.get("/api/admin/users", Access.ADMIN, req -> Json.obj("users", admin.users(req.query.get("q"), req.query.get("kind"))));
        r.get("/api/admin/activity", Access.ADMIN, req -> admin.activity(req.query.get("role"),
                optLong(req.query.get("report")), optLong(req.query.get("user")), 300));
        r.get("/api/admin/reports/{id}", Access.ADMIN, req -> {
            Report rep = reports.getVisible(req.user, req.pathLong("id"));
            List<Object> similar = new ArrayList<>();
            for (Report s : reports.similar(rep.category, rep.lat, rep.lng, rep.id)) {
                similar.add(Json.obj("id", s.id, "code", s.code, "title", s.title, "status", s.status,
                        "meters", Math.round(ReportService.distanceM(rep.lat, rep.lng, s.lat, s.lng)), "createdAt", s.createdAt));
            }
            return Json.obj("report", views.report(rep, req.user, true), "eligibility", admin.eligibility(rep),
                    "similar", similar);
        });
        r.post("/api/admin/reports/{id}/delete", Access.ADMIN, req ->
                Json.obj("report", views.report(admin.remove(req.user, req.pathLong("id"), req.bodyStr("reason")), req.user, true)));
        r.get("/api/admin/users/{id}/reports", Access.ADMIN, req -> {
            long id = req.pathLong("id");
            List<Report> list = admin.reportsBy(id);
            User u = db.userById(id).orElseThrow();
            return Json.obj("user", Json.obj("id", u.id, "name", u.shownName(), "handle", u.handle(), "address", u.address,
                    "barangay", Places.barangayOf(u.address), "suspended", u.suspended, "isAdmin", u.isAdmin()),
                    "reports", views.reports(list, req.user));
        });
        r.post("/api/admin/reports/{id}/decision", Access.ADMIN, req -> {
            Report rep = admin.decide(req.user, req.pathLong("id"), req.bodyStr("decision"), req.bodyStr("reason"), req.bodyStr("note"));
            return Json.obj("report", views.report(rep, req.user, true));
        });
        // Verified → In progress (assign officials) → proof review → Resolved, or Not resolved.
        r.post("/api/admin/reports/{id}/assign", Access.ADMIN, req -> {
            Report rep = admin.assign(req.user, req.pathLong("id"), ids(req.body().get("officials")), req.bodyStr("note"));
            return Json.obj("report", views.report(rep, req.user, true));
        });
        r.post("/api/admin/reports/{id}/proof", Access.ADMIN, req -> {
            Report rep = admin.reviewProof(req.user, req.pathLong("id"), req.bodyStr("decision"), req.bodyStr("reason"));
            return Json.obj("report", views.report(rep, req.user, true));
        });
        r.post("/api/admin/reports/{id}/not-resolved", Access.ADMIN, req -> {
            Report rep = admin.markNotResolved(req.user, req.pathLong("id"), req.bodyStr("reason"));
            return Json.obj("report", views.report(rep, req.user, true));
        });
        r.post("/api/admin/officials/{id}/leaderboard", Access.ADMIN, req -> {
            Official o = admin.setLeaderboardHidden(req.user, req.pathLong("id"), Json.bool(req.body(), "hidden", true),
                    req.bodyStr("reason"));
            return Json.obj("official", o.toMap());
        });

        // ---------------------------------------------------------------- officials (captains and city offices)
        r.get("/api/official/tasks", Access.OFFICIAL, req -> {
            OfficialService.Tasks tasks = officials.tasks(req.user, req.query.get("tab"));
            return Json.obj("official", tasks.official().toMap(), "tab", tasks.tab(), "counts", tasks.counts(),
                    "reports", views.reports(tasks.reports(), req.user));
        });
        r.get("/api/official/reports/{id}", Access.OFFICIAL, req ->
                Json.obj("report", views.report(officials.task(req.user, req.pathLong("id")), req.user, true)));
        r.post("/api/official/reports/{id}/start", Access.OFFICIAL, req ->
                Json.obj("report", views.report(officials.start(req.user, req.pathLong("id"), req.bodyStr("note")), req.user, true)));
        r.post("/api/official/reports/{id}/proof", Access.OFFICIAL, req -> {
            Report rep = officials.submitProof(req.user, req.pathLong("id"), req.bodyStr("photo"), req.bodyStr("note"));
            return Json.obj("report", views.report(rep, req.user, true));
        });
        r.post("/api/admin/users/{id}/suspend", Access.ADMIN, req -> {
            User u = admin.setSuspended(req.user, req.pathLong("id"), Json.bool(req.body(), "suspended", true));
            return Json.obj("suspended", u.suspended);
        });
        r.get("/api/officials", Access.USER, req -> {
            List<Object> list = new ArrayList<>();
            admin.officials().forEach(o -> list.add(o.toMap()));
            return Json.obj("officials", list);
        });
        r.get("/api/officials/{id}", Access.USER, req ->
                views.official(leaderboard.official(req.pathLong("id"), req.query.get("period"),
                        req.query.get("from"), req.query.get("to")), req.user));
        r.post("/api/admin/officials", Access.ADMIN, req ->
                Json.obj("official", admin.addOfficial(req.user, req.bodyStr("name"), req.bodyStr("position"),
                        req.bodyStr("description")).toMap()));

        // ---------------------------------------------------------------- photos (privacy-aware)
        r.get("/uploads/{file}", Access.USER, req -> {
            String file = req.pathParams.get("file");
            Report rep = db.reports.stream().filter(x -> file.equals(x.photoFile) && !x.photoRemoved).findFirst().orElse(null);
            if (rep == null) {
                // A proof photo: public once approved; before that only the admin and the official who sent it.
                Proof proof = null;
                for (Report x : db.reports) for (Proof p : x.proofs) if (file.equals(p.photoFile)) { rep = x; proof = p; }
                if (proof == null || !Views.canSeeProof(req.user, rep, proof)) throw ApiException.notFound("Not found.");
            } else if (!rep.isPublic() && !ReportService.canManage(req.user, rep)) throw ApiException.notFound("Not found.");
            byte[] bytes = images.read(file);
            if (bytes == null) throw ApiException.notFound("Not found.");
            return new RawResponse(200, ImageStore.contentType(file), bytes, "private, max-age=3600");
        });
    }

    private static Long optLong(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("INVALID_ID", "Not a valid id.", null);
        }
    }

    private void startSession(Request req, User u) {
        sessions.destroy(req.sessionToken);
        String token = sessions.create(u.id);
        boolean secure = "https".equalsIgnoreCase(req.header("X-Forwarded-Proto"));
        req.exchange.getResponseHeaders().add("Set-Cookie", SessionStore.cookieHeader(token, secure));
    }

    private void updateSettings(User u, Map<String, Object> body) {
        if (body.containsKey("displayName")) auth.changeDisplayName(u, Json.str(body, "displayName"));
        if (body.containsKey("language")) {
            String lang = Json.str(body, "language");
            if (!"en".equals(lang) && !"fil".equals(lang)) {
                throw ApiException.badRequest("INVALID_LANGUAGE", "Choose English or Filipino.", "language");
            }
            u.language = lang;
        }
        if (body.containsKey("theme")) {
            String theme = Json.str(body, "theme");
            if (theme == null || !List.of("light", "dark", "system").contains(theme)) {
                throw ApiException.badRequest("INVALID_THEME", "Choose Light, Dark or System.", "theme");
            }
            u.theme = theme;
        }
        db.save();
    }


    /** A JSON array of numbers as ids; anything else is ignored. */
    private static List<Long> ids(Object raw) {
        List<Long> out = new ArrayList<>();
        if (raw instanceof List<?> list) for (Object o : list) if (o instanceof Number n) out.add(n.longValue());
        return out;
    }

    private static Double parseCoord(String value) {
        try {
            return value == null ? null : Double.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
