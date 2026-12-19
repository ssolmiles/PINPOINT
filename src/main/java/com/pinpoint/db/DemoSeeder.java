package com.pinpoint.db;

import com.pinpoint.config.AppConfig;
import com.pinpoint.model.Category;
import com.pinpoint.model.Comment;
import com.pinpoint.model.Notification;
import com.pinpoint.model.NotificationType;
import com.pinpoint.model.Official;
import com.pinpoint.model.Progress;
import com.pinpoint.model.Proof;
import com.pinpoint.model.Reaction;
import com.pinpoint.model.ReactionType;
import com.pinpoint.model.Report;
import com.pinpoint.model.ReportStatus;
import com.pinpoint.model.ReportUpdate;
import com.pinpoint.model.Role;
import com.pinpoint.model.User;
import com.pinpoint.service.AuthService;
import com.pinpoint.service.Barangays;
import com.pinpoint.service.Hazard;
import com.pinpoint.service.ImageStore;
import com.pinpoint.service.Messages;
import com.pinpoint.service.Places;

import java.util.List;

/**
 * First-run data: the admin account always, plus (when seed.demo=true) two demo residents and sample reports
 * around the configured map centre. The 27 barangay captains and the city offices come from {@link OfficialDirectory}.
 * Sample resolutions carry an approved proof photo, as real ones must.
 * Sample reports are flagged "sample", and their pictures are captioned as illustrations.
 */
public final class DemoSeeder {
    public static final String DEMO_EMAIL = "alex.rivera@example.com";
    public static final String DEMO_PASSWORD = "Pinpoint1!";
    private static final long HOUR = 60 * 60 * 1000L;
    private static final long DAY = Hazard.DAY_MS;

    private final Database db;
    private final ImageStore images;
    private final double lat;
    private final double lng;
    private final AppConfig config;
    private final long now = System.currentTimeMillis();

    private DemoSeeder(Database db, ImageStore images, AppConfig config) {
        this.db = db;
        this.images = images;
        this.lat = config.mapCenterLat;
        this.lng = config.mapCenterLng;
        this.config = config;
    }

    public static void seed(Database db, AuthService auth, AppConfig config, ImageStore images) {
        if (!db.isEmpty()) return;
        auth.createUser(null, config.adminEmail, "PINPOINT Moderation Desk", config.adminPassword, Role.ADMIN);
        System.out.println("[seed] Admin account: " + config.adminEmail + " / " + config.adminPassword
                + "  (change admin.password in config/pinpoint.properties before a real pilot)");
        if (!config.seedDemoData) return;
        new DemoSeeder(db, images, config).demo(auth);
        System.out.println("[seed] Demo resident: " + DEMO_EMAIL + " / " + DEMO_PASSWORD);
    }

    private void demo(AuthService auth) {
        User alex = auth.createUser("alex_rivera", DEMO_EMAIL, "Pacita Ave, Brgy. Landayan, San Pedro, Laguna",
                DEMO_PASSWORD, Role.USER);
        alex.displayName = "Alex Rivera";
        alex.createdAt -= 30 * DAY;
        User sam = auth.createUser("sam.cruz", "sam.cruz@example.com", "Magsaysay St, Brgy. Pacita 1, San Pedro, Laguna",
                DEMO_PASSWORD, Role.USER);
        sam.displayName = "Sam Cruz";
        sam.createdAt -= 20 * DAY;

        OfficialDirectory.ensure(db, auth, config);
        Official mayor = office("Mayor · San Pedro");
        Official landayan = captain("Landayan");
        Official pacita = captain("Pacita 1");
        Official engineering = office("City Engineering Office");
        Official sanAntonio = captain("San Antonio");
        Official environment = office("City Environment Office");
        Official sanVicente = captain("San Vicente");
        Official cdrrmo = office("City Disaster Risk Office");
        Official nueva = captain("Nueva");
        Official sanRoque = captain("San Roque");

        // Open and in-progress reports.
        Report sidewalk = report(alex, Category.SIDEWALK, "Sirang sidewalk", "Pacita Ave, Brgy. Landayan",
                "May bitak sa sidewalk sa kanto ng Pacita Ave. Delikado sa mga naglalakad, lalo na sa gabi.",
                0.0021, -0.0018, 14 * DAY, landayan, engineering);
        Report canal = report(sam, Category.DRAINAGE, "Baradong kanal", "Magsaysay St, Brgy. Pacita 1",
                "Barado ng plastik ang kanal. Bumabaha sa kalsada kahit mahina lang ang ulan.",
                -0.0034, 0.0026, 5 * DAY, pacita);
        Report light = report(sam, Category.STREETLIGHT, "Sirang streetlight", "National Hwy, Brgy. San Antonio",
                "Dalawang poste ng ilaw ang patay nang mahigit isang linggo. Madilim pagsapit ng 6 PM.",
                0.0046, 0.0041, 9 * DAY, engineering);
        Report pothole = report(alex, Category.ROAD, "Malalim na lubak", "A. Mabini St, Brgy. Poblacion",
                "Malalim na lubak na napupuno ng tubig kapag umuulan. Umiiwas ang mga motorsiklo.",
                -0.0058, -0.0047, 3 * DAY, captain("Poblacion"));
        report(sam, Category.MANHOLE, "Open manhole", "Pacita Complex, Brgy. Pacita 2",
                "Walang takip ang manhole sa tabi ng tawiran. Nilagyan lang ng sanga bilang babala.",
                0.0009, 0.0063, DAY, captain("Pacita 2"));
        progress(canal, Progress.IN_PROGRESS, null, now - DAY, "Naka-schedule na ang paglilinis ng kanal.");
        progress(light, Progress.IN_PROGRESS, null, now - 2 * DAY,
                "Naka-schedule na ang site inspection. May pansamantalang harang para sa kaligtasan.");
        // Waiting for the admin: Captain · Pacita 1 sent proof the canal is clear.
        proof(canal, pacita, now - 3 * HOUR, Proof.Status.SUBMITTED, true,
                "Nilinis na ang kanal at tinanggal ang mga plastik. Wala nang bara.", null);
        canal.updates.add(new ReportUpdate(now - 3 * HOUR, "PROOF", "Proof of repair sent by " + pacita.name + " for review."));
        // Not resolved: the admin did not accept the first proof for the pothole.
        progress(pothole, Progress.IN_PROGRESS, null, now - 2 * DAY, "Sinimulan na ang pag-aayos.");
        proof(pothole, captain("Poblacion"), now - DAY - 6 * HOUR, Proof.Status.DECLINED, false,
                "Tapos na ang patch sa lubak.", "The photo still shows the open pothole. Send a photo after the patch.");
        pothole.progress = Progress.NOT_RESOLVED;
        pothole.updates.add(new ReportUpdate(now - DAY, "NOT_RESOLVED",
                "Not resolved: The photo still shows the open pothole. Send a photo after the patch."));

        // Resolved reports: every office has at least one, so the leaderboard can show a full Top 10.
        Report waste = resolved(sam, Category.OBSTRUCTION, "Basura sa bangketa", "Rizal St, Brgy. San Vicente",
                "Nakatambak ang mga sako ng basura sa bangketa kaya sa kalsada naglalakad ang mga tao.",
                -0.0016, -0.0061, 6 * DAY, 3 * HOUR, environment);
        Report post = resolved(alex, Category.STREETLIGHT, "Sirang poste", "Covered Court Rd, Brgy. Nueva",
                "Kumikislap buong gabi ang ilaw sa pasukan ng covered court.",
                -0.0071, 0.0012, 12 * DAY, 2 * DAY, mayor);
        resolved(sam, Category.ROAD, "Bitak sa kalsada", "Daang Bakal, Brgy. San Roque",
                "Nabasag ang gilid ng kalsada kaya may biglang lubog sa dulo.", 0.0062, -0.0052, 8 * DAY, 4 * DAY, mayor);
        resolved(alex, Category.SIDEWALK, "Sidewalk repaired", "J.P. Rizal St, Brgy. Landayan",
                "Sirang bangketa sa harap ng paaralan.", 0.0035, -0.0065, 10 * DAY, 5 * DAY, landayan);
        resolved(sam, Category.ROAD, "Lubak sa intersection", "Pacita Ave, Brgy. Pacita 2",
                "Malaking lubak sa gitna ng intersection.", -0.0042, 0.0049, 11 * DAY, 6 * DAY, engineering);
        resolved(alex, Category.DRAINAGE, "Baha sa ilalim ng tulay", "Riverside Rd, Brgy. Riverside",
                "Hanggang tuhod ang baha tuwing malakas ang ulan.", 0.0071, 0.0018, 13 * DAY, 3 * DAY, engineering);
        resolved(sam, Category.SIDEWALK, "Sirang gutter", "Calendola Rd, Brgy. Calendola",
                "Gumuho ang gilid ng gutter sa tabi ng bangketa.", -0.0024, -0.0031, 9 * DAY, 20 * HOUR, engineering);
        resolved(alex, Category.ROAD, "Lubak sa tapat ng palengke", "Market Rd, Brgy. Poblacion",
                "Malalim ang lubak sa harap ng palengke.", -0.0049, -0.0012, 7 * DAY, 9 * DAY / 4, mayor);
        resolved(sam, Category.OBSTRUCTION, "Harang sa kalsada", "Magsaysay St, Brgy. Pacita 1",
                "Nakaharang ang mga construction materials sa kalsada.", -0.0029, 0.0034, 6 * DAY, 2 * DAY, pacita);
        resolved(sam, Category.STREETLIGHT, "Patay na ilaw sa kanto", "Pacita Ave, Brgy. Pacita 1",
                "Walang ilaw ang kanto papasok sa subdivision.", -0.0038, 0.0019, 8 * DAY, 5 * HOUR, pacita);
        resolved(alex, Category.SIDEWALK, "Nakaangat na tiles", "Landayan Rd, Brgy. Landayan",
                "Nakaangat ang tiles ng bangketa sa tabi ng simbahan.", 0.0027, -0.0029, 12 * DAY, 7 * DAY, landayan);
        resolved(sam, Category.OBSTRUCTION, "Tambak na basura", "Rizal St, Brgy. San Vicente",
                "Hindi nakolekta ang basura nang tatlong araw.", -0.0011, -0.0055, 5 * DAY, 2 * DAY, environment);
        resolved(alex, Category.DRAINAGE, "Baha sa kalye", "Laram Rd, Brgy. Laram",
                "Hindi humuhupa ang baha sa kalye kahit tumigil na ang ulan.", 0.0052, 0.0057, 10 * DAY, 4 * DAY, cdrrmo);
        resolved(sam, Category.DRAINAGE, "Baradong imburnal", "Cuyab Rd, Brgy. Cuyab",
                "Barado ang imburnal kaya umaapaw ang tubig.", 0.0066, 0.0031, 9 * DAY, 8 * HOUR, cdrrmo);
        resolved(alex, Category.STREETLIGHT, "Sirang ilaw sa highway", "National Hwy, Brgy. San Antonio",
                "Patay ang tatlong ilaw sa gilid ng highway.", 0.0051, 0.0036, 8 * DAY, 3 * DAY, sanAntonio);
        resolved(sam, Category.SIDEWALK, "Sirang bangketa sa plaza", "Plaza St, Brgy. San Vicente",
                "May butas ang bangketa sa tabi ng plaza.", -0.0019, -0.0049, 7 * DAY, 4 * DAY, sanVicente);
        resolved(alex, Category.STREETLIGHT, "Patay na poste sa court", "Covered Court Rd, Brgy. Nueva",
                "Walang ilaw ang basketball court sa gabi.", -0.0066, 0.0021, 6 * DAY, 5 * DAY, nueva);
        resolved(sam, Category.OBSTRUCTION, "Nakaharang na sasakyan", "Daang Bakal, Brgy. San Roque",
                "Matagal nang nakaparada ang sirang sasakyan sa kalsada.", 0.0058, -0.0044, 9 * DAY, 6 * DAY, sanRoque);

        // Waiting in the moderation queue, and one the moderator did not admit.
        Report pending = report(alex, Category.SIDEWALK, "Sirang sidewalk", "Calendola Rd, Brgy. Calendola",
                "Nakaangat ang tiles ng bangketa malapit sa waiting shed. Madaling madapa.",
                0.0031, -0.0039, 5 * HOUR);
        pending.status = ReportStatus.PENDING;
        pending.verifiedAt = 0;
        pending.updates.removeIf(u -> u.kind.equals("VERIFIED"));
        Report rejected = report(alex, Category.DRAINAGE, "Baha sa kanto", "Pacita Ave corner Mabini St, Brgy. Landayan",
                "Bumabaha sa kanto tuwing umuulan.", 0.0012, -0.0024, 2 * DAY);
        rejected.status = ReportStatus.REJECTED;
        rejected.verifiedAt = 0;
        rejected.rejectReason = "Hindi malinaw ang photo. I-upload ulit ang hazard photo.";
        rejected.updates.removeIf(u -> u.kind.equals("VERIFIED"));
        rejected.updates.add(new ReportUpdate(now - DAY, "REJECTED", "Not approved: " + rejected.rejectReason));

        comment(sam, sidewalk, "Dito rin kami dumadaan. Salamat sa pag-pin!", now - 12 * 60 * 1000L);
        comment(sam, sidewalk, "Sa kabilang sidewalk muna tayo dumaan. Ingat!", now - 2 * 60 * 1000L);
        comment(alex, light, "Madilim pa rin ngayong gabi. Sana maayos na agad.", now - 2 * DAY);
        react(sam, sidewalk);
        react(alex, light);
        react(alex, waste);
        sidewalk.views = 128;
        light.views = 64;

        // A few inbox items so the Account dashboard is not empty on first run.
        inbox(alex, NotificationType.VERIFIED, sidewalk, sidewalk.verifiedAt, "verified", "code", sidewalk.code, "title", sidewalk.title);
        inbox(alex, NotificationType.COMMENT, sidewalk, now - 12 * 60 * 1000L, "comment",
                "user", sam.shownName(), "code", sidewalk.code, "text", "Dito rin kami dumadaan. Salamat sa pag-pin!");
        inbox(alex, NotificationType.REACTION, sidewalk, now - 2 * 60 * 1000L, "reaction", "user", sam.shownName(), "code", sidewalk.code);
        inbox(alex, NotificationType.REJECTED, rejected, now - DAY, "rejected", "code", rejected.code, "reason", rejected.rejectReason);
        inbox(alex, NotificationType.TAG, post, post.resolvedAt, "resolvedProof", "official", mayor.name, "code", post.code);
        User landayanAccount = db.accountOf(landayan.id).orElseThrow();
        inbox(landayanAccount, NotificationType.TASK, sidewalk, sidewalk.verifiedAt, "taggedVerified",
                "code", sidewalk.code, "title", sidewalk.title);
        for (User admin : db.admins()) {
            inbox(admin, NotificationType.PROOF, canal, now - 3 * HOUR, "proofSubmitted", "official", pacita.name, "code", canal.code);
        }

        db.save();
    }

    private Official captain(String barangay) {
        return db.captainOf(barangay).orElseThrow();
    }

    private Official office(String name) {
        return db.officials.stream().filter(o -> o.name.equals(name)).findFirst().orElseThrow();
    }

    /** A sample proof photo: "after repair" when it was accepted, the unfixed scene when it was not. */
    private void proof(Report r, Official by, long at, Proof.Status status, boolean fixed, String note, String reviewNote) {
        Proof p = new Proof();
        p.id = db.newProofId();
        p.officialId = by.id;
        p.userId = db.accountOf(by.id).map(u -> u.id).orElse(0L);
        p.photoFile = images.savePng(fixed ? DemoPhotos.fixedPng(r.category, r.id) : DemoPhotos.png(r.category, r.id + 99));
        p.note = note;
        p.submittedAt = at;
        p.status = status;
        p.sample = true;
        if (status != Proof.Status.SUBMITTED) {
            p.reviewedAt = Math.min(now, at + 2 * HOUR);
            p.reviewNote = reviewNote;
        }
        r.proofs.add(p);
    }

    /** A verified sample report with an illustration, {@code age} ago, offset from the map centre. */
    private Report report(User owner, Category cat, String title, String location, String description,
                          double dLat, double dLng, long age, Official... tagged) {
        Report r = new Report();
        r.id = db.newReportId();
        r.code = db.newReportCode();
        r.ownerId = owner.id;
        r.category = cat;
        r.title = title;
        r.locationText = location;
        r.description = description;
        double[] at = inBarangay(Places.barangayOf(location), dLat, dLng, r.id);
        r.lat = at == null ? lat + dLat : at[0];
        r.lng = at == null ? lng + dLng : at[1];
        r.createdAt = now - age;
        r.updatedAt = r.createdAt;
        r.status = ReportStatus.VERIFIED;
        r.verifiedAt = r.createdAt + 2 * HOUR;
        r.progress = Progress.OPEN;
        r.sample = true;
        r.photoFile = images.savePng(DemoPhotos.png(cat, r.id));
        for (Official o : tagged) r.taggedOfficialIds.add(o.id);
        r.updates.add(new ReportUpdate(r.createdAt, "SUBMITTED", "Report submitted and waiting for review."));
        r.updates.add(new ReportUpdate(r.verifiedAt, "VERIFIED", "Verified and published on the public map."));
        db.reports.add(r);
        return r;
    }

    /**
     * A spot inside the barangay for a sample pin: a small offset (up to about 450 m) from a point well inside its
     * outline, kept only if it is still inside. Null when the outlines are not loaded.
     */
    static double[] inBarangay(String barangay, double dLat, double dLng, long salt) {
        Barangays places = Barangays.get();
        if (barangay == null || !places.loaded()) return null;
        double[] c = places.center(barangay).orElse(null);
        if (c == null) return null;
        for (double scale : new double[] {0.6, 0.35, 0.15}) {
            double la = c[0] + dLat * scale + ((salt * 37) % 7 - 3) * 0.00003;
            double ln = c[1] + dLng * scale + ((salt * 53) % 7 - 3) * 0.00003;
            if (places.isIn(barangay, la, ln)) return new double[] {la, ln};
        }
        return c;
    }

    /** Demo residents made before display names existed get theirs (QA, Mari: revision D). */
    public static void nameDemoResidents(Database db) {
        boolean changed = false;
        for (String[] d : new String[][] {{DEMO_EMAIL, "Alex Rivera"}, {"sam.cruz@example.com", "Sam Cruz"}}) {
            User u = db.userByEmail(d[0]).orElse(null);
            if (u != null && u.displayName == null) { u.displayName = d[1]; changed = true; }
        }
        if (changed) db.save();
    }

    /**
     * Sample reports seeded before the barangay outlines were added sat around the map centre, not in their
     * barangay. Moves each sample pin that is outside the barangay in its address (resident reports are never moved).
     */
    public static void placeSamplesInBarangays(Database db) {
        if (!Barangays.get().loaded()) return;
        int moved = 0;
        for (Report r : db.reports) {
            if (!r.sample) continue;
            String b = Places.barangayOf(r.locationText);
            if (b == null || Barangays.get().isIn(b, r.lat, r.lng)) continue;
            double[] at = inBarangay(b, (r.id % 5 - 2) * 0.002, (r.id % 3 - 1) * 0.002, r.id);
            if (at == null) continue;
            r.lat = at[0];
            r.lng = at[1];
            moved++;
        }
        if (moved > 0) {
            db.save();
            System.out.println("[seed] Moved " + moved + " sample pins into their barangays.");
        }
    }

    /** A sample report resolved {@code resolvedAgo} ago and credited to {@code by}. */
    private Report resolved(User owner, Category cat, String title, String location, String description,
                            double dLat, double dLng, long age, long resolvedAgo, Official by) {
        Report r = report(owner, cat, title, location, description, dLat, dLng, age, by);
        progress(r, Progress.RESOLVED, by, now - resolvedAgo, null);
        return r;
    }

    private void progress(Report r, Progress p, Official by, long at, String text) {
        r.progress = p;
        r.updatedAt = Math.max(r.updatedAt, at);
        if (p == Progress.RESOLVED) {
            r.resolvedAt = at;
            r.resolvedByOfficialId = by.id;
            proof(r, by, at - 2 * HOUR, Proof.Status.APPROVED, true, "Naayos na. Narito ang larawan pagkatapos ng repair.", null);
            r.updates.add(new ReportUpdate(at - 2 * HOUR, "PROOF", "Proof of repair sent by " + by.name + " for review."));
            r.updates.add(new ReportUpdate(at, "RESOLVED", "Resolved. Credited to " + by.name + " (" + by.position + ")."));
        } else if (text != null) {
            r.updates.add(new ReportUpdate(at, "PROGRESS", text));
        }
    }

    private void comment(User u, Report r, String text, long at) {
        Comment c = new Comment();
        c.id = db.newCommentId();
        c.reportId = r.id;
        c.userId = u.id;
        c.text = text;
        c.createdAt = at;
        db.comments.add(c);
    }

    private void inbox(User u, NotificationType type, Report r, long at, String key, String... values) {
        Notification n = new Notification();
        n.id = db.newNotificationId();
        n.userId = u.id;
        n.type = type;
        n.reportId = r.id;
        n.message = Messages.text(u.language, key, values);
        n.messageKey = key;
        n.values = List.of(values);
        n.createdAt = at;
        db.notifications.add(n);
    }

    private void react(User u, Report r) {
        Reaction x = new Reaction();
        x.reportId = r.id;
        x.userId = u.id;
        x.type = ReactionType.HELPFUL;
        x.createdAt = now;
        db.reactions.add(x);
    }
}
