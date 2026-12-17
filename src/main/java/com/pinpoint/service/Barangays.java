package com.pinpoint.service;

import com.pinpoint.http.ApiException;
import com.pinpoint.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Where a map point is (QA, Josh: accurate mapping, barangay, pinning and place). The 27 barangays of San Pedro,
 * Laguna, from OpenStreetMap boundaries in web/assets/san-pedro-barangays.json (also drawn on the Drop Pin map).
 * Maharlika and San Lorenzo Ruiz are only points in OpenStreetMap, so they cover a small circle around the point.
 * Borders get a little slack, because a pin on a boundary street can sit on either side.
 *
 * Without the file every check passes and nothing is filled in, as before.
 */
public final class Barangays {
    /** Metres per degree at San Pedro's latitude (14.35° N). */
    private static final double KX = 107_800, KY = 110_600;
    /** A point-only barangay is chosen within this distance of its point… */
    static final double POINT_RADIUS_M = 300;
    /** …and accepted as the resident's choice within this distance. */
    static final double POINT_ACCEPT_M = 600;
    /** A pin this close to a barangay's border may be filed under it. */
    static final double BORDER_SLACK_M = 150;

    private record Shape(String name, double lng, double lat, List<double[][]> rings, double areaM2) { }

    private static volatile Barangays current = new Barangays(List.of());

    private final List<Shape> shapes;

    private Barangays(List<Shape> shapes) {
        this.shapes = shapes;
    }

    public static Barangays get() {
        return current;
    }

    /** Reads the boundary file; a missing or unreadable file leaves the checks off (with a note in the log). */
    @SuppressWarnings("unchecked")
    public static void load(Path file) {
        if (!Files.isRegularFile(file)) {
            System.err.println("[places] " + file + " not found: barangay checks are off.");
            return;
        }
        try {
            Map<String, Object> root = (Map<String, Object>) Json.parse(Files.readString(file, StandardCharsets.UTF_8));
            List<Shape> out = new ArrayList<>();
            for (Object o : Json.list(root, "barangays")) {
                Map<String, Object> b = (Map<String, Object>) o;
                String name = Places.requireBarangay(Json.str(b, "name"));
                List<Object> c = (List<Object>) b.get("center");
                List<double[][]> rings = new ArrayList<>();
                double area = 0;
                for (Object r : (List<Object>) b.get("rings")) {
                    List<Object> pts = (List<Object>) r;
                    double[][] ring = new double[pts.size()][];
                    for (int i = 0; i < pts.size(); i++) {
                        List<Object> p = (List<Object>) pts.get(i);
                        ring[i] = new double[] {((Number) p.get(0)).doubleValue(), ((Number) p.get(1)).doubleValue()};
                    }
                    rings.add(ring);
                    area += Math.abs(signedArea(ring));
                }
                out.add(new Shape(name, ((Number) c.get(0)).doubleValue(), ((Number) c.get(1)).doubleValue(), rings, area));
            }
            if (out.size() != Places.BARANGAYS.size()) {
                System.err.println("[places] " + file + " lists " + out.size() + " barangays, expected " + Places.BARANGAYS.size() + ".");
            }
            current = new Barangays(List.copyOf(out));
        } catch (IOException | RuntimeException e) {
            System.err.println("[places] could not read " + file + ": " + e + ". Barangay checks are off.");
        }
    }

    public boolean loaded() {
        return !shapes.isEmpty();
    }

    /**
     * The barangay at a point: a point-only barangay close by, else the outline it is in (the smaller one where
     * OpenStreetMap outlines overlap), else an outline within the border slack. Null outside San Pedro.
     */
    public String at(double lat, double lng) {
        Shape near = null;
        double best = Double.MAX_VALUE;
        for (Shape s : shapes) {
            if (!s.rings.isEmpty()) continue;
            double d = metres(lat, lng, s.lat, s.lng);
            if (d <= POINT_RADIUS_M && d < best) { best = d; near = s; }
        }
        if (near != null) return near.name;
        Shape in = null;
        for (Shape s : shapes) {
            if (!s.rings.isEmpty() && contains(s, lat, lng) && (in == null || s.areaM2 < in.areaM2)) in = s;
        }
        if (in != null) return in.name;
        for (Shape s : shapes) {
            if (s.rings.isEmpty()) continue;
            double d = edgeDistance(s, lat, lng);
            if (d <= BORDER_SLACK_M && d < best) { best = d; near = s; }
        }
        return near == null ? null : near.name;
    }

    /** Every barangay a resident may reasonably file this point under (borders and point-only barangays have slack). */
    public Set<String> acceptable(double lat, double lng) {
        Set<String> ok = new LinkedHashSet<>();
        for (Shape s : shapes) {
            boolean yes = s.rings.isEmpty() ? metres(lat, lng, s.lat, s.lng) <= POINT_ACCEPT_M
                    : contains(s, lat, lng) || edgeDistance(s, lat, lng) <= BORDER_SLACK_M;
            if (yes) ok.add(s.name);
        }
        return ok;
    }

    /** Inside San Pedro (any barangay, with the border slack). True when the boundary file is not loaded. */
    public boolean inArea(double lat, double lng) {
        return !loaded() || !acceptable(lat, lng).isEmpty();
    }

    /** A point well inside the barangay, for placing sample pins and moving the map to it. */
    public Optional<double[]> center(String barangay) {
        return shapes.stream().filter(s -> s.name.equals(barangay)).findFirst().map(s -> new double[] {s.lat, s.lng});
    }

    /** {@code true} when the point is inside this barangay's outline (or near a point-only barangay). */
    public boolean isIn(String barangay, double lat, double lng) {
        return shapes.stream().filter(s -> s.name.equals(barangay)).findFirst()
                .map(s -> s.rings.isEmpty() ? metres(lat, lng, s.lat, s.lng) <= POINT_RADIUS_M : contains(s, lat, lng))
                .orElse(false);
    }

    /**
     * Server check for a report's pin and barangay: the pin must be in San Pedro, and the barangay chosen must be
     * the one the pin is in (or one of the neighbours across a border it is close to).
     */
    public void check(double lat, double lng, String barangay) {
        if (!loaded()) return;
        Set<String> ok = acceptable(lat, lng);
        if (ok.isEmpty()) {
            throw ApiException.badRequest("OUTSIDE_AREA",
                    "This spot is outside San Pedro, Laguna. Move the pin inside the city.", "location");
        }
        if (barangay != null && !ok.contains(barangay)) {
            String there = at(lat, lng);
            throw ApiException.badRequest("BARANGAY_MISMATCH", there == null
                    ? "The pin is not in Brgy. " + barangay + ". Move the pin or choose the barangay it is in."
                    : "The pin is in Brgy. " + there + ", not Brgy. " + barangay + ". Move the pin or choose Brgy. " + there + ".",
                    "barangay").withDetails(Map.of("barangay", there == null ? "" : there));
        }
    }

    /** For the browser: which barangay is at a point, and whether it is in the city. */
    public Map<String, Object> describe(double lat, double lng) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("barangay", at(lat, lng));
        m.put("inArea", inArea(lat, lng));
        return m;
    }

    // ------------------------------------------------------------------ geometry (flat-earth metres: fine at city scale)

    private static double metres(double lat1, double lng1, double lat2, double lng2) {
        return Math.hypot((lng1 - lng2) * KX, (lat1 - lat2) * KY);
    }

    /** Even–odd rule over every ring, so holes count as outside. */
    private static boolean contains(Shape s, double lat, double lng) {
        boolean in = false;
        for (double[][] r : s.rings) {
            for (int i = 0, j = r.length - 1; i < r.length; j = i++) {
                double xi = r[i][0], yi = r[i][1], xj = r[j][0], yj = r[j][1];
                if ((yi > lat) != (yj > lat) && lng < (xj - xi) * (lat - yi) / (yj - yi) + xi) in = !in;
            }
        }
        return in;
    }

    private static double edgeDistance(Shape s, double lat, double lng) {
        double best = Double.MAX_VALUE;
        for (double[][] r : s.rings) {
            for (int i = 0; i + 1 < r.length; i++) {
                double ax = (r[i][0] - lng) * KX, ay = (r[i][1] - lat) * KY;
                double bx = (r[i + 1][0] - lng) * KX, by = (r[i + 1][1] - lat) * KY;
                double dx = bx - ax, dy = by - ay;
                double len2 = dx * dx + dy * dy;
                double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / len2));
                best = Math.min(best, Math.hypot(ax + t * dx, ay + t * dy));
            }
        }
        return best;
    }

    private static double signedArea(double[][] ring) {
        double a = 0;
        for (int i = 0, j = ring.length - 1; i < ring.length; j = i++) {
            a += (ring[j][0] * KX) * (ring[i][1] * KY) - (ring[i][0] * KX) * (ring[j][1] * KY);
        }
        return a / 2;
    }
}
