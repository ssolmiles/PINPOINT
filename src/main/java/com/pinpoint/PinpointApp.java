package com.pinpoint;

import com.pinpoint.api.Api;
import com.pinpoint.api.Views;
import com.pinpoint.config.AppConfig;
import com.pinpoint.service.Barangays;
import com.pinpoint.db.Database;
import com.pinpoint.db.DemoSeeder;
import com.pinpoint.db.OfficialDirectory;
import com.pinpoint.http.Router;
import com.pinpoint.http.SessionStore;
import com.pinpoint.http.StaticFileHandler;
import com.pinpoint.service.AdminService;
import com.pinpoint.service.AuthService;
import com.pinpoint.service.Geocoder;
import com.pinpoint.service.ImageStore;
import com.pinpoint.service.InteractionService;
import com.pinpoint.service.LeaderboardService;
import com.pinpoint.service.Mailer;
import com.pinpoint.service.NotificationService;
import com.pinpoint.service.OfficialService;
import com.pinpoint.service.ProfanityFilter;
import com.pinpoint.service.ReportService;
import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.concurrent.Executors;

/**
 * PINPOINT: A Web-Based Citizen Reporting and Public Hazard Mapping System
 * for Smart Community Safety and Accountability.
 *
 * Starts the Java web server that hosts the HTML/CSS/JavaScript front end (web/) and the REST API (/api).
 * Run from the project folder:  java -cp out com.pinpoint.PinpointApp   (or use run.bat / run.sh)
 */
public final class PinpointApp {

    private PinpointApp() { }

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args.length > 0 ? args[0] : ".").toAbsolutePath().normalize();
        AppConfig config = AppConfig.load(root);

        Database db = Database.open(config);
        SessionStore sessions = new SessionStore();
        Mailer mailer = new Mailer(config.dataDir, config.properties);
        ProfanityFilter profanity = new ProfanityFilter(config.profanityFile);
        ImageStore images = new ImageStore(config.dataDir);
        NotificationService notifications = new NotificationService(db);

        AuthService auth = new AuthService(db, sessions, mailer, profanity);
        ReportService reports = new ReportService(db, config, profanity, images, notifications);
        InteractionService interactions = new InteractionService(db, profanity, notifications);
        AdminService admin = new AdminService(db, notifications, profanity);
        LeaderboardService leaderboard = new LeaderboardService(db, config.longUnresolvedDays);
        OfficialService officials = new OfficialService(db, notifications, profanity, images);
        Views views = new Views(db, config, interactions);
        Geocoder geocoder = new Geocoder(config.properties);

        // Barangay outlines (OpenStreetMap) for Drop Pin auto-fill and the pin / barangay checks.
        Barangays.load(config.webDir.resolve("assets/san-pedro-barangays.json"));
        DemoSeeder.seed(db, auth, config, images);
        DemoSeeder.placeSamplesInBarangays(db);
        DemoSeeder.nameDemoResidents(db);
        OfficialDirectory.ensure(db, auth, config);   // the 27 barangay captains and city offices, with accounts

        Router router = new Router(db, sessions, new StaticFileHandler(config.webDir));
        new Api(db, config, sessions, auth, reports, interactions, admin, leaderboard, notifications, images, views, mailer, geocoder,
                officials)
                .register(router);

        HttpServer server = HttpServer.create(new InetSocketAddress(config.port), 0);
        server.createContext("/", router);
        server.setExecutor(Executors.newFixedThreadPool(16));
        server.start();
        System.out.println("PINPOINT is running at http://localhost:" + config.port + "  (Ctrl+C to stop)");
    }
}
