package com.pinpoint.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Serves the front end (web/index.html, css, js, icons) with path-traversal protection. */
public class StaticFileHandler implements HttpHandler {
    private static final Map<String, String> TYPES = Map.of(
            "html", "text/html; charset=utf-8",
            "css", "text/css; charset=utf-8",
            "js", "text/javascript; charset=utf-8",
            "svg", "image/svg+xml",
            "png", "image/png",
            "jpg", "image/jpeg",
            "ico", "image/x-icon",
            "json", "application/json; charset=utf-8",
            "webmanifest", "application/manifest+json");

    private final Path root;

    public StaticFileHandler(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod().toUpperCase();
        if (!method.equals("GET") && !method.equals("HEAD")) {
            send(ex, 405, "text/plain", "Method not allowed".getBytes(StandardCharsets.UTF_8), method);
            return;
        }
        String path = ex.getRequestURI().getPath();
        if (path.equals("/") || path.isEmpty()) path = "/index.html";

        Path file = root.resolve(path.substring(1)).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) {
            send(ex, 404, "text/plain; charset=utf-8", "Not found".getBytes(StandardCharsets.UTF_8), method);
            return;
        }
        String name = file.getFileName().toString();
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase() : "";
        String type = TYPES.getOrDefault(ext, "application/octet-stream");
        // Code (html, js, css) is revalidated on every load so an update never mixes old and new modules;
        // the ETag keeps that cheap (304 when unchanged). Images may be reused for five minutes.
        boolean code = ext.equals("html") || ext.equals("js") || ext.equals("css") || ext.equals("webmanifest");
        String etag = "\"" + Long.toHexString(Files.getLastModifiedTime(file).toMillis()) + "-" + Long.toHexString(Files.size(file)) + "\"";
        ex.getResponseHeaders().set("Cache-Control", code ? "no-cache" : "public, max-age=300");
        ex.getResponseHeaders().set("ETag", etag);
        if (etag.equals(ex.getRequestHeaders().getFirst("If-None-Match"))) {
            Router.securityHeaders(ex);
            ex.sendResponseHeaders(304, -1);
            ex.close();
            return;
        }
        send(ex, 200, type, Files.readAllBytes(file), method);
    }

    private static void send(HttpExchange ex, int status, String type, byte[] body, String method) throws IOException {
        Router.securityHeaders(ex);
        ex.getResponseHeaders().set("Content-Type", type);
        if (method.equals("HEAD")) {
            ex.sendResponseHeaders(status, -1);
            return;
        }
        ex.sendResponseHeaders(status, body.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(body);
        }
    }
}
