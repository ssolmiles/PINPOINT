package com.pinpoint.db;

import com.pinpoint.config.AppConfig;
import com.pinpoint.model.Category;
import com.pinpoint.model.Comment;
import com.pinpoint.model.Notification;
import com.pinpoint.model.NotificationType;
import com.pinpoint.model.Official;
import com.pinpoint.model.Progress;
import com.pinpoint.model.Reaction;
import com.pinpoint.model.ReactionType;
import com.pinpoint.model.Report;
import com.pinpoint.model.ReportStatus;
import com.pinpoint.model.ReportUpdate;
import com.pinpoint.model.Role;
import com.pinpoint.model.User;
import com.pinpoint.service.AuthService;
import com.pinpoint.service.Hazard;

/**
 * First-run data: the admin account always, plus (when seed.demo=true) a demo resident, a few offices
 * for the leaderboard and sample reports around the configured map centre. Sample reports are
 * flagged "sample" and labelled in the UI so nobody mistakes them for real hazards.
 */
public final class DemoSeeder {
    public static final String DEMO_EMAIL = "alex.rivera@example.com";
    public static final String DEMO_PASSWORD = "Pinpoint1!";

    private DemoSeeder() { }

    public static void seed(Database db, AuthService auth, AppConfig config) {
        if (!db.isEmpty()) return;
        auth.createUser(config.adminEmail, "PINPOINT Moderation Desk", config.adminPassword, Role.ADMIN);
        System.out.println("[seed] Admin account: " + config.adminEmail + " / " + config.adminPassword
                + "  (change admin.password in config/pinpoint.properties before a real pilot)");
        if (!config.seedDemoData) return;

        User alex = auth.createUser(DEMO_EMAIL, "Pacita Ave, Brgy. Landayan, San Pedro, Laguna", DEMO_PASSWORD, Role.USER);
        alex.createdAt -= 30 * Hazard.DAY_MS;
        User sam = auth.createUser("sam.cruz@example.com", "Magsaysay St, Brgy. Pacita 1, San Pedro, Laguna", DEMO_PASSWORD, Role.USER);
        sam.createdAt -= 20 * Hazard.DAY_MS;

        Official mayor = official(db, "Mayor · San Pedro", "Office of the City Mayor", "City-wide roads and drainage response.");
        Official landayan = official(db, "Captain · Landayan", "Barangay Landayan", "Sidewalk and neighborhood safety.");
        Official pacita = official(db, "Captain · Pacita 1", "Barangay Pacita 1", "Streetlights and road obstructions.");
        Official engineering = official(db, "City Engineering Office", "City of San Pedro", "Road, sidewalk and drainage repairs.");
        official(db, "Captain · San Antonio", "Barangay San Antonio", "Neighborhood roads and lighting.");
        Official environment = official(db, "City Environment Office", "City of San Pedro", "Waste collection and clean-up.");
        official(db, "Captain · San Vicente", "Barangay San Vicente", "Sidewalks and drainage.");
        official(db, "City Disaster Risk Office", "CDRRMO San Pedro", "Flooding and disaster response.");
        official(db, "Captain · Nueva", "Barangay Nueva", "Streetlights and public spaces.");
        official(db, "Captain · San Roque", "Barangay San Roque", "Road obstructions and clean-up.");

        double lat = config.mapCenterLat;
        double lng = config.mapCenterLng;
        long now = System.currentTimeMillis();
        long hour = 60 * 60 * 1000L;

        Report sidewalk = report(db, alex, Category.SIDEWALK, "Sirang sidewalk", "Pacita Ave, Brgy. Landayan",
                "May bitak sa sidewalk sa kanto ng Pacita Ave. Delikado sa mga naglalakad, lalo na sa gabi.",
                lat + 0.0021, lng - 0.0018, now - 14 * Hazard.DAY_MS, landayan, engineering);
        Report canal = report(db, sam, Category.DRAINAGE, "Baradong kanal", "Magsaysay St, Brgy. Pacita 1",
                "Barado ng plastik ang kanal. Bumabaha sa kalsada kahit mahina lang ang ulan.",
                lat - 0.0034, lng + 0.0026, now - 5 * Hazard.DAY_MS, pacita);
        Report light = report(db, sam, Category.STREETLIGHT, "Sirang streetlight", "National Hwy, Brgy. San Antonio",
                "Dalawang poste ng ilaw ang patay nang mahigit isang linggo. Madilim pagsapit ng 6 PM.",
                lat + 0.0046, lng + 0.0041, now - 9 * Hazard.DAY_MS, engineering);
        report(db, alex, Category.ROAD, "Malalim na lubak", "A. Mabini St, Brgy. Poblacion",
                "Malalim na lubak na napupuno ng tubig kapag umuulan. Umiiwas ang mga motorsiklo.",
                lat - 0.0058, lng - 0.0047, now - 3 * Hazard.DAY_MS);
        report(db, sam, Category.MANHOLE, "Open manhole", "Pacita Complex, Brgy. Pacita 2",
                "Walang takip ang manhole sa tabi ng tawiran. Nilagyan lang ng sanga bilang babala.",
                lat + 0.0009, lng + 0.0063, now - Hazard.DAY_MS);
        Report waste = report(db, sam, Category.OBSTRUCTION, "Basura sa bangketa", "Rizal St, Brgy. San Vicente",
                "Nakatambak ang mga sako ng basura sa bangketa kaya sa kalsada naglalakad ang mga tao.",
                lat - 0.0016, lng - 0.0061, now - 6 * Hazard.DAY_MS, environment);
        Report post = report(db, alex, Category.STREETLIGHT, "Sirang poste", "Brgy. Nueva",
                "Kumikislap buong gabi ang ilaw sa pasukan ng covered court.",
                lat - 0.0071, lng + 0.0012, now - 12 * Hazard.DAY_MS, mayor);
        Report crack = report(db, sam, Category.ROAD, "Bitak sa kalsada", "Brgy. San Roque",
                "Nabasag ang gilid ng kalsada kaya may biglang lubog sa dulo.",
                lat + 0.0062, lng - 0.0052, now - 8 * Hazard.DAY_MS, mayor);
        Report repaired = report(db, alex, Category.SIDEWALK, "Sidewalk repaired", "Brgy. Landayan",
                "Sirang bangketa sa harap ng paaralan.",
                lat + 0.0035, lng - 0.0065, now - 10 * Hazard.DAY_MS, landayan);

        progress(sidewalk, Progress.OPEN, null, 0, null);
        progress(canal, Progress.IN_PROGRESS, null, now - Hazard.DAY_MS, "Naka-schedule na ang paglilinis ng kanal.");
        progress(light, Progress.IN_PROGRESS, null, now - 2 * Hazard.DAY_MS,
                "Naka-schedule na ang site inspection. May pansamantalang harang para sa kaligtasan.");
        progress(waste, Progress.RESOLVED, environment, now - 3 * hour, null);
        progress(post, Progress.RESOLVED, mayor, now - 2 * Hazard.DAY_MS, null);
        progress(crack, Progress.RESOLVED, mayor, now - 4 * Hazard.DAY_MS, null);
        progress(repaired, Progress.RESOLVED, landayan, now - 5 * Hazard.DAY_MS, null);

        // Waiting in the moderation queue, and one the moderator did not admit.
        Report pending = report(db, alex, Category.SIDEWALK, "Sirang sidewalk", "Calendola Rd, Brgy. Calendola",
                "Nakaangat ang tiles ng bangketa malapit sa waiting shed. Madaling madapa.",
                lat + 0.0031, lng - 0.0039, now - 5 * hour);
        pending.status = ReportStatus.PENDING;
        pending.verifiedAt = 0;
        pending.updates.removeIf(u -> u.kind.equals("VERIFIED"));
        Report rejected = report(db, alex, Category.DRAINAGE, "Baha sa kanto", "Brgy. Landayan",
                "Bumabaha sa kanto tuwing umuulan.", lat + 0.0012, lng - 0.0024, now - 2 * Hazard.DAY_MS);
        rejected.status = ReportStatus.REJECTED;
        rejected.verifiedAt = 0;
        rejected.rejectReason = "Hindi malinaw ang photo. I-upload ulit ang hazard photo.";
        rejected.updates.removeIf(u -> u.kind.equals("VERIFIED"));
        rejected.updates.add(new ReportUpdate(now - Hazard.DAY_MS, "REJECTED", "Not approved: " + rejected.rejectReason));

        comment(db, sam, sidewalk, "Dito rin kami dumadaan. Salamat sa pag-pin!", now - 12 * 60 * 1000L);
        comment(db, sam, sidewalk, "Sa kabilang sidewalk muna tayo dumaan. Ingat!", now - 2 * 60 * 1000L);
        comment(db, alex, light, "Madilim pa rin ngayong gabi. Sana maayos na agad.", now - 2 * Hazard.DAY_MS);
        react(db, sam, sidewalk, ReactionType.HELPFUL);
        react(db, alex, light, ReactionType.HELPFUL);
        react(db, alex, waste, ReactionType.HELPFUL);
        sidewalk.views = 128;
        light.views = 64;

        // A few inbox items so the Account dashboard is not empty on first run.
        inbox(db, alex, NotificationType.VERIFIED, sidewalk, "Your report " + sidewalk.code
                + " (" + sidewalk.title + ") was verified and is now on the public map.", sidewalk.verifiedAt);
        inbox(db, alex, NotificationType.COMMENT, sidewalk, "New comment on your report " + sidewalk.code
                + ": \"Dito rin kami dumadaan. Salamat sa pag-pin!\"", now - 12 * 60 * 1000L);
        inbox(db, alex, NotificationType.REACTION, sidewalk, "Someone reacted to your report " + sidewalk.code + ".",
                now - 2 * 60 * 1000L);
        inbox(db, alex, NotificationType.REJECTED, rejected, "Your report " + rejected.code + " was not approved: "
                + rejected.rejectReason, now - Hazard.DAY_MS);
        inbox(db, alex, NotificationType.TAG, post, mayor.name + " was tagged as resolving your report "
                + post.code + ".", post.resolvedAt);

        db.save();
        System.out.println("[seed] Demo resident: " + DEMO_EMAIL + " / " + DEMO_PASSWORD);
    }

    private static Official official(Database db, String name, String position, String description) {
        Official o = new Official();
        o.id = db.newOfficialId();
        o.name = name;
        o.position = position;
        o.description = description;
        db.officials.add(o);
        return o;
    }

    private static Report report(Database db, User owner, Category cat, String title, String location,
                                 String description, double lat, double lng, long createdAt, Official... tagged) {
        Report r = new Report();
        r.id = db.newReportId();
        r.code = db.newReportCode();
        r.ownerId = owner.id;
        r.category = cat;
        r.title = title;
        r.locationText = location;
        r.description = description;
        r.lat = lat;
        r.lng = lng;
        r.createdAt = createdAt;
        r.updatedAt = createdAt;
        r.status = ReportStatus.VERIFIED;
        r.verifiedAt = createdAt + 2 * 60 * 60 * 1000L;
        r.sample = true;
        for (Official o : tagged) r.taggedOfficialIds.add(o.id);
        r.updates.add(new ReportUpdate(createdAt, "SUBMITTED", "Report submitted and waiting for review."));
        r.updates.add(new ReportUpdate(r.verifiedAt, "VERIFIED", "Verified and published on the public map."));
        db.reports.add(r);
        return r;
    }

    private static void progress(Report r, Progress p, Official by, long at, String text) {
        r.progress = p;
        if (p == Progress.RESOLVED) {
            r.resolvedAt = at;
            r.resolvedByOfficialId = by.id;
            r.updates.add(new ReportUpdate(at, "RESOLVED", "Resolved. Credited to " + by.name + " (" + by.position + ")."));
        } else if (text != null) {
            r.updates.add(new ReportUpdate(at, "PROGRESS", text));
        }
    }

    private static void comment(Database db, User u, Report r, String text, long at) {
        Comment c = new Comment();
        c.id = db.newCommentId();
        c.reportId = r.id;
        c.userId = u.id;
        c.text = text;
        c.createdAt = at;
        db.comments.add(c);
    }

    private static void inbox(Database db, User u, NotificationType type, Report r, String message, long at) {
        Notification n = new Notification();
        n.id = db.newNotificationId();
        n.userId = u.id;
        n.type = type;
        n.reportId = r.id;
        n.message = message;
        n.createdAt = at;
        db.notifications.add(n);
    }

    private static void react(Database db, User u, Report r, ReactionType t) {
        Reaction x = new Reaction();
        x.reportId = r.id;
        x.userId = u.id;
        x.type = t;
        x.createdAt = System.currentTimeMillis();
        db.reactions.add(x);
    }
}
