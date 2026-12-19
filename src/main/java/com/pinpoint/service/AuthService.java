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
    private final ProfanityFilter profanity;
    private final Map<String, Failures> failedLogins = new HashMap<>();
    private final Map<String, ResetCode> resetCodes = new HashMap<>();
    private final SecureRandom random = new SecureRandom();

    public AuthService(Database db, SessionStore sessions, Mailer mailer, ProfanityFilter profanity) {
        this.db = db;
        this.profanity = profanity;
        this.sessions = sessions;
        this.mailer = mailer;
    }

    /**
     * Create Account. The address is a typed street plus a barangay picked from the list
     * (QA: dropdown with typing). Checks run top to bottom in the form's order.
     */
    public User register(String displayName, String username, String email, String street, String barangay, String password,
                         String language) {
        String shown = Validator.displayName(displayName);
        String name = Validator.username(username);
        String cleanEmail = Validator.email(email);
        String cleanStreet = Validator.street(street);
        String brgy = Places.requireBarangay(barangay);
        Validator.password(password, "password");
        profanity.check(shown, "displayName", "display name");
        profanity.check(name + " " + cleanStreet, "username", "username or street");
        if (db.userByUsername(name).isPresent()) {
            throw ApiException.badRequest("USERNAME_TAKEN", "That username is already taken.", "username");
        }
        if (db.userByEmail(cleanEmail).isPresent()) {
            throw ApiException.badRequest("ACCOUNT_EXISTS", "Account already exists", "email");
        }
        User u = createUser(name, cleanEmail, Places.compose(cleanStreet, brgy) + ", San Pedro, Laguna", password, Role.USER);
        u.displayName = shown;
        if ("fil".equals(language)) u.language = "fil";
        db.log(u, "REGISTERED", null, u.id, "Brgy. " + brgy);
        db.save();
        return u;
    }

    /** Settings › Profile: a resident changes their display name (the @username stays). Logged for the audit trail. */
    public void changeDisplayName(User u, String raw) {
        if (!u.isResident()) {
            throw ApiException.forbidden("Admin and official accounts use the name of their office.");
        }
        String shown = Validator.displayName(raw);
        profanity.check(shown, "displayName", "display name");
        if (shown.equals(u.displayName)) return;
        String before = u.shownName();
        u.displayName = shown;
        db.log(u, "PROFILE_UPDATED", null, u.id, before + " → " + shown);
    }

    /** Used by registration and the first-run seeder. */
    public User createUser(String username, String email, String address, String password, Role role) {
        User u = new User();
        u.id = db.newUserId();
        u.username = username;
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
            throw Validator.empty(isBlank(email) ? "email" : "password");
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
        db.log(user, "SIGNED_IN", null, null, null);
        db.save();
        return user;
    }

    /**
     * Step 1 of password recovery: email a 6-digit code. Unknown emails get the same answer,
     * so the form does not reveal who has an account.
     */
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
        boolean sent = mailer.send(clean, "Your PINPOINT verification code",
                "Your PINPOINT verification code is " + code + ".\n\nIt expires in 10 minutes. "
                        + "If you did not ask to reset your password, you can ignore this email.");
        if (!sent) {
            resetCodes.remove(clean);
            throw new ApiException(503, "MAIL_FAILED", "We could not send the email right now. Please try again in a few minutes.", "email");
        }
    }

    /** Step 2: check the code (does not use it up, so the user can then choose a new password). */
    public void verifyCode(String email, String code) {
        checkCode(Validator.email(email), code, false);
    }

    /** Step 3: set the new password with a valid code. Ends every existing session for that account. */
    public void resetPassword(String email, String code, String newPassword) {
        String clean = Validator.email(email);
        Validator.password(newPassword, "password");
        checkCode(clean, code, false);
        User user = db.userByEmail(clean).orElseThrow(() -> invalidCode());
        if (PasswordHasher.matches(newPassword, user.passwordSalt, user.passwordHash)
                || user.previousPasswords.stream().anyMatch(entry -> {
                    int split = entry.indexOf(':');
                    return split > 0 && PasswordHasher.matches(newPassword, entry.substring(0, split), entry.substring(split + 1));
                })) {
            throw ApiException.badRequest("PASSWORD_REUSED", "Choose a password you have not used before.", "password");
        }
        user.previousPasswords.add(0, user.passwordSalt + ":" + user.passwordHash);
        if (user.previousPasswords.size() > 5) user.previousPasswords = new java.util.ArrayList<>(user.previousPasswords.subList(0, 5));
        user.passwordSalt = PasswordHasher.newSalt();
        user.passwordHash = PasswordHasher.hash(newPassword, user.passwordSalt);
        resetCodes.remove(clean);
        failedLogins.remove(clean);
        sessions.destroyAllFor(user.id);
        db.log(user, "PASSWORD_RESET", null, null, null);
        db.save();
    }

    private void checkCode(String email, String code, boolean consume) {
        if (code == null || !code.trim().matches("\\d{6}")) {
            throw ApiException.badRequest("INVALID_CODE", "Please enter the correct verification code.", "code");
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
        return ApiException.badRequest("INVALID_CODE", "Please enter the correct verification code.", "code");
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
