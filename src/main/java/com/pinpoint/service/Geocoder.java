package com.pinpoint.service;

import com.pinpoint.http.ApiException;
import com.pinpoint.util.Json;
import com.pinpoint.util.Tls;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.Normalizer;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Drop Pin auto-fill: turns the point placed on the map into a street and a San Pedro barangay,
 * using OpenStreetMap's Nominatim reverse geocoder. Only the coordinates are sent, never who is asking.
 * Answers are cached, and requests are spaced at least a second apart as Nominatim's usage policy asks.
 */
public class Geocoder {
    private static final List<String> BARANGAY_KEYS =
            List.of("quarter", "village", "suburb", "neighbourhood", "hamlet", "city_district", "residential");
    private static final List<String> STREET_KEYS = List.of("road", "pedestrian", "footway", "path", "residential", "neighbourhood");
    private static final int CACHE_SIZE = 1000;

    private final boolean enabled;
    private final String endpoint;
    private final String userAgent;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).sslContext(Tls.context()).build();
    private final Map<String, Map<String, Object>> cache = new LinkedHashMap<>(64, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Map<String, Object>> e) {
            return size() > CACHE_SIZE;
        }
    };
    private long lastCall;

    public Geocoder(Properties p) {
        enabled = Boolean.parseBoolean(p.getProperty("geocode.enabled", "true"));
        endpoint = p.getProperty("geocode.url", "https://nominatim.openstreetmap.org/reverse");
        String contact = p.getProperty("geocode.contact", "").trim();
        userAgent = "PINPOINT/1.0 (San Pedro community hazard reporting" + (contact.isEmpty() ? "" : "; " + contact) + ")";
    }

    public boolean enabled() {
        return enabled;
    }

    /** {street, barangay, inArea, label} for a map point; street or barangay is null when it cannot be told. */
    public Map<String, Object> reverse(double lat, double lng) {
        if (!enabled) {
            // Lookups off: the barangay still comes from the outlines; the resident types the street.
            Barangays local = Barangays.get();
            if (!local.loaded()) throw unavailable();
            String b = local.at(lat, lng);
            return Json.obj("street", null, "barangay", b, "inArea", local.inArea(lat, lng), "label", b == null ? null : "Brgy. " + b);
        }
        String key = String.format(Locale.ROOT, "%.4f,%.4f", lat, lng);   // about 11 m: nearby taps share one lookup
        synchronized (cache) {
            Map<String, Object> hit = cache.get(key);
            if (hit != null) return hit;
        }
        Barangays local = Barangays.get();
        Map<String, Object> result;
        try {
            result = parse(fetch(lat, lng));
        } catch (RuntimeException e) {   // lookup failed or not the JSON we expect
            // The barangay still comes from the outlines; the resident types the street.
            if (!local.loaded()) throw e instanceof ApiException a ? a : unavailable();
            String b = local.at(lat, lng);
            return Json.obj("street", null, "barangay", b, "inArea", local.inArea(lat, lng), "label", b == null ? null : "Brgy. " + b);
        }
        // The barangay outlines decide the barangay and whether the spot is in San Pedro; Nominatim gives the street.
        if (local.loaded()) {
            String b = local.at(lat, lng);
            String street = Json.str(result, "street");
            result = Json.obj("street", street, "barangay", b, "inArea", local.inArea(lat, lng),
                    "label", street == null ? (b == null ? null : "Brgy. " + b) : b == null ? street : Places.compose(street, b));
        }
        synchronized (cache) {
            cache.put(key, result);
        }
        return result;
    }

    private String fetch(double lat, double lng) {
        String url = String.format(Locale.ROOT, "%s?format=jsonv2&addressdetails=1&zoom=18&accept-language=en&lat=%.6f&lon=%.6f",
                endpoint, lat, lng);
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .GET().build();
        try {
            waitTurn();
            HttpResponse<String> res = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                System.err.println("[geocode] lookup answered HTTP " + res.statusCode());
                throw unavailable();
            }
            return res.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (java.io.IOException | IllegalArgumentException e) {
            System.err.println("[geocode] lookup failed: " + e);
            throw unavailable();
        }
    }

    /** At most one request per second to the public service. */
    private synchronized void waitTurn() throws InterruptedException {
        long wait = lastCall + 1000 - System.currentTimeMillis();
        if (wait > 0) Thread.sleep(wait);
        lastCall = System.currentTimeMillis();
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> parse(String body) {
        Object root = Json.parse(body);
        if (!(root instanceof Map<?, ?> rootMap) || !(rootMap.get("address") instanceof Map<?, ?> addr)) {
            return Json.obj("street", null, "barangay", null, "inArea", false, "label", null);
        }
        Map<String, Object> a = (Map<String, Object>) addr;
        String city = first(a, List.of("city", "town", "municipality"));
        boolean inArea = city == null || norm(city).contains("sanpedro");
        String barangay = null;
        if (inArea) {
            for (String k : BARANGAY_KEYS) {
                barangay = match(Json.str(a, k));
                if (barangay != null) break;
            }
        }
        String street = first(a, STREET_KEYS);
        String house = Json.str(a, "house_number");
        if (street != null && house != null && !house.isBlank()) street = house.trim() + " " + street;
        if (street != null && street.length() > 100) street = street.substring(0, 100).trim();
        String label = street == null ? (barangay == null ? null : "Brgy. " + barangay)
                : barangay == null ? street : Places.compose(street, barangay);
        return Json.obj("street", street, "barangay", barangay, "inArea", inArea, "label", label);
    }

    private static String first(Map<String, Object> a, List<String> keys) {
        for (String k : keys) {
            String v = Json.str(a, k);
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    /** The listed barangay this OSM name refers to ("Pacita I" is "Pacita 1", "Sto. Niño" is "Santo Niño"), or null. */
    static String match(String name) {
        if (name == null) return null;
        String n = norm(name);
        if (n.isEmpty()) return null;
        for (String b : Places.BARANGAYS) if (norm(b).equals(n)) return b;
        return null;
    }

    /** Lower case, no accents, dots, punctuation, "Barangay" prefix or spaces; Roman I and II become digits. */
    static String norm(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        n = n.replace(".", "")                        // "G.S.I.S." -> "gsis", "Sto." -> "sto"
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\b(barangay|brgy|bgy|complex)\\b", " ")
                .replaceAll("\\bsto\\b", "santo")
                .replaceAll("\\bii\\b", "2")
                .replaceAll("\\bi\\b", "1");
        return n.replaceAll("\\s+", "");
    }

    private static ApiException unavailable() {
        return new ApiException(503, "GEOCODE_UNAVAILABLE",
                "The address for this spot could not be looked up. Type the street and choose the barangay.");
    }
}
