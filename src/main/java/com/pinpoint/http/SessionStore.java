package com.pinpoint.http;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory login sessions. A random token goes into an HttpOnly cookie; restarting the server logs everyone out. */
public class SessionStore {
    public static final String COOKIE = "PP_SESSION";
    private static final long TTL_MS = 7L * 24 * 60 * 60 * 1000;   // 7 days

    private record Session(long userId, long expiresAt) { }

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    public String create(long userId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.put(token, new Session(userId, System.currentTimeMillis() + TTL_MS));
        return token;
    }

    public Long userIdFor(String token) {
        if (token == null) return null;
        Session s = sessions.get(token);
        if (s == null) return null;
        if (s.expiresAt < System.currentTimeMillis()) {
            sessions.remove(token);
            return null;
        }
        return s.userId;
    }

    public void destroy(String token) {
        if (token != null) sessions.remove(token);
    }

    /** Ends every session of a user, e.g. after a password reset. */
    public void destroyAllFor(long userId) {
        Iterator<Map.Entry<String, Session>> it = sessions.entrySet().iterator();
        while (it.hasNext()) if (it.next().getValue().userId == userId) it.remove();
    }

    public static String cookieHeader(String token, boolean secure) {
        return COOKIE + "=" + token + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + (TTL_MS / 1000)
                + (secure ? "; Secure" : "");
    }

    public static String clearCookieHeader() {
        return COOKIE + "=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0";
    }
}
