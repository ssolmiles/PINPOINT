package com.pinpoint.http;

import com.pinpoint.model.User;
import com.pinpoint.util.Json;
import com.sun.net.httpserver.HttpExchange;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Convenience wrapper around one HTTP request. */
public class Request {
    public final HttpExchange exchange;
    public final String method;
    public final String path;
    public final Map<String, String> pathParams;
    public final Map<String, String> query;
    private final String rawBody;
    private Map<String, Object> body;
    public User user;          // set by the router when a valid session cookie is present
    public String sessionToken;

    Request(HttpExchange exchange, String path, Map<String, String> pathParams, String rawBody) {
        this.exchange = exchange;
        this.method = exchange.getRequestMethod().toUpperCase();
        this.path = path;
        this.pathParams = pathParams;
        this.query = parseQuery(exchange.getRequestURI().getRawQuery());
        this.rawBody = rawBody;
    }

    /** Parsed JSON body (empty map when there is none). */
    public Map<String, Object> body() {
        if (body == null) {
            if (rawBody == null || rawBody.isBlank()) {
                body = new HashMap<>();
            } else {
                try {
                    body = Json.parseObject(rawBody);
                } catch (IllegalArgumentException e) {
                    throw ApiException.badRequest("BAD_JSON", "The request body is not valid JSON.", null);
                }
            }
        }
        return body;
    }

    public String bodyStr(String key) {
        Object v = body().get(key);
        return v == null ? null : String.valueOf(v);
    }

    public long pathLong(String name) {
        try {
            return Long.parseLong(pathParams.get(name));
        } catch (NumberFormatException e) {
            throw ApiException.notFound("Not found.");
        }
    }

    public String header(String name) {
        return exchange.getRequestHeaders().getFirst(name);
    }

    public String cookie(String name) {
        String all = header("Cookie");
        if (all == null) return null;
        for (String part : all.split(";")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length == 2 && kv[0].equals(name)) return kv[1];
        }
        return null;
    }

    public String clientIp() {
        return exchange.getRemoteAddress() == null ? "unknown" : exchange.getRemoteAddress().getAddress().getHostAddress();
    }

    public User requireUser() {
        if (user == null) throw new ApiException(401, "UNAUTHENTICATED", "Please log in first.");
        return user;
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> q = new HashMap<>();
        if (raw == null || raw.isEmpty()) return q;
        for (String pair : raw.split("&")) {
            String[] kv = pair.split("=", 2);
            String k = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
            String v = kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "";
            q.put(k, v);
        }
        return q;
    }
}
