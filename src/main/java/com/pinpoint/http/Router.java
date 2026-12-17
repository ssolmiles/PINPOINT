package com.pinpoint.http;

import com.pinpoint.db.Database;
import com.pinpoint.model.User;
import com.pinpoint.util.Json;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Routes /api/... and /uploads/... requests to handler methods and turns their return values into JSON.
 * Anything else is passed to the static file handler (the HTML/CSS/JS front end).
 */
public class Router implements HttpHandler {

    public enum Access { PUBLIC, USER, ADMIN, OFFICIAL }

    @FunctionalInterface
    public interface Handler {
        Object handle(Request req) throws Exception;
    }

    private record Route(String method, String[] segments, Access access, Handler handler) { }

    private static final int MAX_BODY_BYTES = 15 * 1024 * 1024; // photo (10 MB) + base64 overhead

    private final List<Route> routes = new ArrayList<>();
    private final Database db;
    private final SessionStore sessions;
    private final HttpHandler staticFiles;

    public Router(Database db, SessionStore sessions, HttpHandler staticFiles) {
        this.db = db;
        this.sessions = sessions;
        this.staticFiles = staticFiles;
    }

    public void get(String pattern, Access access, Handler h) { add("GET", pattern, access, h); }
    public void post(String pattern, Access access, Handler h) { add("POST", pattern, access, h); }
    public void put(String pattern, Access access, Handler h) { add("PUT", pattern, access, h); }
    public void delete(String pattern, Access access, Handler h) { add("DELETE", pattern, access, h); }

    private void add(String method, String pattern, Access access, Handler h) {
        routes.add(new Route(method, split(pattern), access, h));
    }

    private static String[] split(String path) {
        String p = path.startsWith("/") ? path.substring(1) : path;
        if (p.endsWith("/")) p = p.substring(0, p.length() - 1);
        return p.isEmpty() ? new String[0] : p.split("/");
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            if (!path.startsWith("/api/") && !path.startsWith("/uploads/")) {
                staticFiles.handle(ex);
                return;
            }
            dispatch(ex, path);
        } catch (Exception e) {
            e.printStackTrace();
            sendJson(ex, 500, error("SERVER_ERROR", "Something went wrong on our side. Please try again.", null));
        } finally {
            ex.close();
        }
    }

    private void dispatch(HttpExchange ex, String path) throws IOException {
        String method = ex.getRequestMethod().toUpperCase();
        String[] parts = split(path);

        Route match = null;
        Map<String, String> params = null;
        boolean pathExists = false;
        for (Route r : routes) {
            Map<String, String> p = matchSegments(r.segments, parts);
            if (p == null) continue;
            pathExists = true;
            if (r.method.equals(method)) {
                match = r;
                params = p;
                break;
            }
        }
        if (match == null) {
            int status = pathExists ? 405 : 404;
            sendJson(ex, status, error(pathExists ? "METHOD_NOT_ALLOWED" : "NOT_FOUND", "Not found.", null));
            return;
        }

        String body = null;
        if (!method.equals("GET")) {
            // Only JSON bodies are accepted for state-changing calls. Browsers cannot send
            // application/json cross-site without a CORS preflight, which blocks CSRF.
            String ct = ex.getRequestHeaders().getFirst("Content-Type");
            if (ct == null || !ct.toLowerCase().startsWith("application/json")) {
                sendJson(ex, 415, error("UNSUPPORTED_MEDIA_TYPE", "Send requests as application/json.", null));
                return;
            }
            body = readBody(ex.getRequestBody());
            if (body == null) {
                sendJson(ex, 413, error("TOO_LARGE", "That upload is too large. Photos can be up to 10 MB.", "photo"));
                return;
            }
        }

        Request req = new Request(ex, path, params, body);
        try {
            Object result;
            synchronized (db) {
                req.sessionToken = req.cookie(SessionStore.COOKIE);
                Long uid = sessions.userIdFor(req.sessionToken);
                if (uid != null) req.user = db.userById(uid).orElse(null);
                checkAccess(match.access, req.user);
                result = match.handler.handle(req);
            }
            if (result instanceof RawResponse raw) {
                sendRaw(ex, raw);
            } else {
                sendJson(ex, 200, result == null ? Json.obj("ok", true) : result);
            }
        } catch (ApiException e) {
            Map<String, Object> err = Json.obj("code", e.code, "message", e.getMessage(), "field", e.field);
            if (e.details != null) err.put("details", e.details);
            sendJson(ex, e.status, Json.obj("error", err));
        } catch (Exception e) {
            e.printStackTrace();
            sendJson(ex, 500, error("SERVER_ERROR", "Something went wrong on our side. Please try again.", null));
        }
    }

    private static void checkAccess(Access access, User user) {
        if (access == Access.PUBLIC) return;
        if (user == null) throw new ApiException(401, "UNAUTHENTICATED", "Please log in first.");
        if (access == Access.ADMIN && !user.isAdmin()) throw ApiException.forbidden("Admins only.");
        if (access == Access.OFFICIAL && !user.isOfficial()) throw ApiException.forbidden("Officials only.");
    }

    private static Map<String, String> matchSegments(String[] pattern, String[] parts) {
        if (pattern.length != parts.length) return null;
        Map<String, String> params = new HashMap<>();
        for (int i = 0; i < pattern.length; i++) {
            String seg = pattern[i];
            if (seg.startsWith("{") && seg.endsWith("}")) {
                params.put(seg.substring(1, seg.length() - 1), parts[i]);
            } else if (!seg.equals(parts[i])) {
                return null;
            }
        }
        return params;
    }

    private static String readBody(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        int n;
        int total = 0;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > MAX_BODY_BYTES) return null;
            out.write(buf, 0, n);
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private static Map<String, Object> error(String code, String message, String field) {
        return Json.obj("error", Json.obj("code", code, "message", message, "field", field));
    }

    public static void securityHeaders(HttpExchange ex) {
        var h = ex.getResponseHeaders();
        h.set("X-Content-Type-Options", "nosniff");
        h.set("X-Frame-Options", "DENY");
        h.set("Referrer-Policy", "same-origin");
        h.set("Content-Security-Policy",
                "default-src 'self'; img-src 'self' data: blob: https://tile.openstreetmap.org https://*.tile.openstreetmap.org; "
                        + "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; "
                        + "font-src 'self' https://fonts.gstatic.com; script-src 'self'; "
                        + "connect-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'");
    }

    private static void sendJson(HttpExchange ex, int status, Object body) throws IOException {
        byte[] bytes = Json.write(body).getBytes(StandardCharsets.UTF_8);
        securityHeaders(ex);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendRaw(HttpExchange ex, RawResponse raw) throws IOException {
        securityHeaders(ex);
        ex.getResponseHeaders().set("Content-Type", raw.contentType());
        ex.getResponseHeaders().set("Cache-Control", raw.cacheControl());
        ex.sendResponseHeaders(raw.status(), raw.body().length == 0 ? -1 : raw.body().length);
        if (raw.body().length > 0) {
            try (OutputStream os = ex.getResponseBody()) {
                os.write(raw.body());
            }
        }
    }
}
