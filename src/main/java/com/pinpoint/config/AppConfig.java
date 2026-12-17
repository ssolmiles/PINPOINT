package com.pinpoint.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Reads config/pinpoint.properties. Every value has a safe default so the app still starts without the file. */
public final class AppConfig {
    public final int port;
    public final Path webDir;
    public final Path dataDir;
    public final Path profanityFile;
    public final boolean seedDemoData;
    public final String adminEmail;
    public final String adminPassword;
    public final String officialPassword;
    public final double mapCenterLat;
    public final double mapCenterLng;
    public final int mapDefaultZoom;
    public final String areaName;
    public final int longUnresolvedDays;
    public final double serviceRadiusKm;
    public final int maxReportsPerDay;
    /** Storage: "json" (data/pinpoint-db.json, default) or "mysql". */
    public final String dbType;
    public final String dbUrl;
    public final String dbUser;
    public final String dbPassword;
    /** Every setting as read, for parts that own their own keys (the mailer's mail.* settings). */
    public final Properties properties;

    private AppConfig(Properties p, Path root) {
        port = Integer.parseInt(p.getProperty("server.port", "8080"));
        webDir = root.resolve(p.getProperty("web.dir", "web"));
        dataDir = root.resolve(p.getProperty("data.dir", "data"));
        profanityFile = root.resolve(p.getProperty("profanity.file", "config/profanity-words.txt"));
        seedDemoData = Boolean.parseBoolean(p.getProperty("seed.demo", "true"));
        adminEmail = p.getProperty("admin.email", "admin@pinpoint.local");
        adminPassword = p.getProperty("admin.password", "Admin1234!");
        officialPassword = p.getProperty("official.password", "Official1!");
        mapCenterLat = Double.parseDouble(p.getProperty("map.center.lat", "14.3580"));
        mapCenterLng = Double.parseDouble(p.getProperty("map.center.lng", "121.0480"));
        mapDefaultZoom = Integer.parseInt(p.getProperty("map.zoom", "15"));
        areaName = p.getProperty("map.area.name", "San Pedro, Laguna");
        longUnresolvedDays = Integer.parseInt(p.getProperty("aging.long.unresolved.days", "8"));
        serviceRadiusKm = Double.parseDouble(p.getProperty("service.radius.km", "6"));
        maxReportsPerDay = Integer.parseInt(p.getProperty("reports.max.per.day", "10"));
        dbType = p.getProperty("db.type", "json").trim().toLowerCase();
        dbUrl = p.getProperty("db.url", "jdbc:mysql://localhost:3306/pinpoint?useSSL=false&allowPublicKeyRetrieval=true"
                + "&serverTimezone=UTC&characterEncoding=UTF-8").trim();
        dbUser = p.getProperty("db.user", "pinpoint").trim();
        dbPassword = p.getProperty("db.password", "");
        properties = p;
    }

    public static AppConfig load(Path root) {
        Properties p = new Properties();
        Path file = root.resolve("config/pinpoint.properties");
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                p.load(in);
            } catch (IOException e) {
                System.err.println("[config] Could not read " + file + ": " + e.getMessage());
            }
        }
        // Environment variable override for the port (handy on hosting platforms).
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.isBlank()) p.setProperty("server.port", envPort.trim());
        // Keep the database password out of the file if you like: PINPOINT_DB_PASSWORD wins over db.password.
        String envDb = System.getenv("PINPOINT_DB_PASSWORD");
        if (envDb != null && !envDb.isBlank()) p.setProperty("db.password", envDb);
        return new AppConfig(p, root);
    }
}
