package com.pinpoint.service;

import com.pinpoint.db.Database;
import com.pinpoint.http.ApiException;
import com.pinpoint.http.SessionStore;
import com.pinpoint.model.Role;
import com.pinpoint.model.User;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;

/** Module A: Access and Account Management (log in, registration, password recovery, log out). */
public class AuthService {
    private static final int MAX_FAILED_LOGINS = 5;
    private static final long LOCK_WINDOW_MS = 15 * 60 * 1000;
    private static final long CODE_TTL_MS = 10 * 60 * 1000;
    private static final int MAX_CODE_ATTEMPTS = 5;

    private record Failures(int count, long firstAt) { }

    private record ResetCode(String codeHash, String salt, long expiresAt, int attempts, long sentAt) { }

    private final Database db;
    private final SessionStore sessions;
    private final Mailer mailer;
    private final Map<String, Failures> failedLogins = new HashMap<>();
    private final Map<String, ResetCode> resetCodes = new HashMap<>();
    private final SecureRandom random = new SecureRandom();

    public AuthService(Database db, SessionStore sessions, Mailer mailer) {
        this.db = db;
        this.sessions = sessions;
        this.mailer = mailer;
    }

    public User register(String email, String address, String password) {
        // Same order as the Create Account screens: empty fields, then format, then duplicates.
        if (isBlank(email) || isBlank(address) || password == null || password.isEmpty()) {
            String field = isBlank(email) ? "email" : isBlank(address) ? "address" : "password";
            throw ApiException.badRequest("EMPTY_FIELDS", Validator.EMPTY_MESSAGE, field);
        }
        String cleanEmail = Validator.email(email);
        String cleanAddress = Validator.maxLength(Validator.cleanText(address), 160, "address", "Address");
        Validator.password(password, "password");
        if (db.userByEmail(cleanEmail).isPresent()) {
            throw ApiException.badRequest("ACCOUNT_EXISTS", "Account already exists", "email");
        }
        return createUser(cleanEmail, cleanAddress, password, Role.USER);
    }

    /** Used by registration and the first-run seeder. */
    public User createUser(String email, String address, String password, Role role) {
        User u = new User();
        u.id = db.newUserId();
        u.email = email.trim().toLowerCase();
        u.address = address;
        u.passwordSalt = PasswordHasher.newSalt();
        u.passwordHash = PasswordHasher.hash(password, u.passwordSalt);
        u.role = role;
        u.createdAt = System.currentTimeMillis();
        db.users.add(u);
        db.save();
        return u;
    }

    public User login(String email, String password) {
        if (isBlank(email) || password == null || password.isEmpty()) {
            throw ApiException.badRequest("EMPTY_FIELDS", Validator.EMPTY_MESSAGE, isBlank(email) ? "email" : "password");
        }
        String key = email.trim().toLowerCase();
        Failures f = failedLogins.get(key);
        long now = System.currentTimeMillis();
        if (f != null && now - f.firstAt > LOCK_WINDOW_MS) {
            failedLogins.remove(key);
            f = null;
        }
        if (f != null && f.count >= MAX_FAILED_LOGINS) {
            throw new ApiException(429, "TOO_MANY_ATTEMPTS",
                    "Too many attempts. Please wait 15 minutes or reset your password.", "password");
        }
        User user = db.userByEmail(key).orElse(null);
        if (user == null) {
            throw ApiException.badRequest("ACCOUNT_NOT_FOUND", "Please create an account", "email");
        }
        if (!PasswordHasher.matches(password, user.passwordSalt, user.passwordHash)) {
            failedLogins.put(key, f == null ? new Failures(1, now) : new Failures(f.count + 1, f.firstAt));
            throw ApiException.badRequest("WRONG_PASSWORD", "Please enter your correct password", "password");
        }
        failedLogins.remove(key);
        return user;
    }

    /** Step 1 of password recovery: email a 6-digit code. Always answers the same way to avoid leaking accounts. */
    public void requestReset(String email) {
        String clean = Validator.email(email);
        User user = db.userByEmail(clean).orElse(null);
        if (user == null) return;
        ResetCode existing = resetCodes.get(clean);
        long now = System.currentTimeMillis();
        if (existing != null && now - existing.sentAt < 60_000) {
            throw new ApiException(429, "TOO_SOON", "A code was just sent. Please wait a minute before asking again.", "email");
        }
        String code = String.format("%06d", random.nextInt(1_000_000));
        String salt = PasswordHasher.newSalt();
        resetCodes.put(clean, new ResetCode(PasswordHasher.hash(code, salt), salt, now + CODE_TTL_MS, 0, now));
        mailer.send(clean, "Your PINPOINT verification code",
                "Your verification code is " + code + ".\nIt expires in 10 minutes. "
                        + "If you did not ask to reset your password, you can ignore this email.");
    }

    /** Step 2: check the code (does not use it up, so the user can then choose a new password). */
    public void verifyCode(String email, String code) {
        checkCode(Validator.email(email), code, false);
    }

    /** Step 3: set the new password with a valid code. Ends every existing session for that account. */
    public void resetPassword(String email, String code, String newPassword) {
        String clean = Validator.email(email);
        Validator.password(newPassword, "password");
        checkCode(clean, code, true);
        User user = db.userByEmail(clean).orElseThrow(() -> invalidCode());
        user.passwordSalt = PasswordHasher.newSalt();
        user.passwordHash = PasswordHasher.hash(newPassword, user.passwordSalt);
        failedLogins.remove(clean);
        sessions.destroyAllFor(user.id);
        db.save();
    }

    private void checkCode(String email, String code, boolean consume) {
        if (code == null || !code.trim().matches("\\d{6}")) {
            throw ApiException.badRequest("INVALID_CODE", "Enter the 6-digit code from your email.", "code");
        }
        ResetCode rc = resetCodes.get(email);
        long now = System.currentTimeMillis();
        if (rc == null || rc.expiresAt < now || rc.attempts >= MAX_CODE_ATTEMPTS) {
            resetCodes.remove(email);
            throw ApiException.badRequest("CODE_EXPIRED", "That code has expired. Request a new one.", "code");
        }
        if (!PasswordHasher.matches(code.trim(), rc.salt, rc.codeHash)) {
            resetCodes.put(email, new ResetCode(rc.codeHash, rc.salt, rc.expiresAt, rc.attempts + 1, rc.sentAt));
            throw invalidCode();
        }
        if (consume) resetCodes.remove(email);
    }

    private static ApiException invalidCode() {
        return ApiException.badRequest("INVALID_CODE", "That code is not correct.", "code");
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
