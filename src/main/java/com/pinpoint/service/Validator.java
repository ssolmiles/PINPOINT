package com.pinpoint.service;

import com.pinpoint.http.ApiException;

import java.net.URI;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Input validation shared by all modules. Every message names the field it is about
 * (QA: "use simple and specific messages"); the browser shows the same message in the user's language.
 */
public final class Validator {
    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z][A-Za-z0-9._]{2,19}$");
    /** A person's name: letters (any language, ñ included), spaces, dots, hyphens and apostrophes. */
    private static final Pattern DISPLAY_NAME = Pattern.compile("^\\p{L}[\\p{L}\\p{M} .'\\-]{1,39}$");
    private static final Pattern STREET_CHARS = Pattern.compile("^[\\p{L}\\p{M}0-9 .,#'/&()\\-]+$");
    /** A house, block or lot number, or a word that names a street or place (English and Filipino). */
    private static final Pattern STREET_HINT = Pattern.compile("(?iU)\\d|\\b(st|street|ave|avenue|rd|road|blvd|boulevard|"
            + "dr|drive|ln|lane|hwy|highway|hiway|ext|extension|cir|circle|ct|court|way|alley|kalye|daan|purok|sitio|zone|"
            + "blk|block|lot|phase|ph|subd|subdivision|village|vill|homes|heights|hills|compound|cmpd|apt|apartment|unit|"
            + "bldg|building|tower|residences|condo|condominium|townhomes|estate|estates|park|plaza|interior|looban)\\b");
    private static final Pattern STREET_AREA = Pattern.compile("(?iU)\\b(brgy|barangay|san pedro|laguna)\\b");
    private static final Pattern MEANINGFUL = Pattern.compile(".*[\\p{L}\\p{N}].*", Pattern.DOTALL);

    /** How each form field is named in messages. */
    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("email", "email address"), Map.entry("password", "password"), Map.entry("username", "username"), Map.entry("displayName", "display name"),
            Map.entry("street", "street"), Map.entry("barangay", "barangay"), Map.entry("address", "address"),
            Map.entry("title", "report title"), Map.entry("description", "description"),
            Map.entry("locationText", "location"), Map.entry("category", "hazard type"),
            Map.entry("customHazard", "hazard name"), Map.entry("photo", "photo"), Map.entry("text", "comment"),
            Map.entry("reason", "reason"), Map.entry("code", "verification code"), Map.entry("url", "link"),
            Map.entry("name", "name"), Map.entry("position", "position"), Map.entry("note", "note"),
            Map.entry("officials", "official"));

    private Validator() { }

    static String label(String field) {
        return LABELS.getOrDefault(field, "input");
    }

    public static ApiException empty(String field) {
        // Pick-from-a-list fields say "choose"; typed fields say "enter".
        boolean choice = field.equals("category") || field.equals("barangay") || field.equals("photo");
        return ApiException.badRequest("EMPTY_FIELDS",
                (choice ? "Please choose a " : "Please enter your ") + label(field) + ".", field);
    }

    public static String required(String value, String field) {
        if (value == null || value.isBlank()) throw empty(field);
        return value.trim();
    }

    /** Text that is only symbols ("!!!") is not a real title, location or description. */
    public static String meaningful(String value, String field) {
        if (value != null && !MEANINGFUL.matcher(value).matches()) {
            throw ApiException.badRequest("INVALID_INPUT", "Please enter a valid " + label(field) + ".", field);
        }
        return value;
    }

    private static final Pattern LETTERS = Pattern.compile("\\p{L}+");
    private static final Pattern CONSONANT_RUN = Pattern.compile("[b-df-hj-np-tv-xz]{6,}");
    private static final Pattern REPEATED_CHUNK = Pattern.compile("(\\p{L}{2,4})\\1{2,}");
    private static final Pattern MIXED = Pattern.compile("\\p{L}+\\d+\\p{L}+");
    /** Runs of neighbouring keys: "asdf", "qwerty", "hjkl"… */
    private static final Pattern KEYBOARD = Pattern.compile("qwer|wert|erty|rtyu|tyui|yuio|uiop|asdf|sdfg|dfgh|fghj|ghjk|hjkl|zxcv|xcvb|cvbn|vbnm");

    /**
     * QA (Drop Pin): a description must be readable words, not keyboard mashing such as
     * "hdodgdgdhdhjshskshsjshdhdk" or "hdid74hdjd@/7/"$?hehe". Works for English, Filipino and Taglish:
     * it looks at the shape of words (vowels, long consonant runs, repeated chunks, letters mixed with digits)
     * rather than at a dictionary, and rejects the text when most of it looks random.
     */
    public static String readable(String value, String field) {
        if (value == null || value.isBlank()) return value;
        String text = value.toLowerCase(java.util.Locale.ROOT);
        long symbols = text.chars().filter(c -> !Character.isLetterOrDigit(c) && !Character.isWhitespace(c)
                && ".,!?'\"()-/:;#&%".indexOf(c) < 0).count();
        boolean tooManySymbols = symbols * 4 > text.replaceAll("\\s", "").length();
        String[] tokens = text.trim().split("\\s+");
        int words = 0;
        int odd = 0;
        for (String token : tokens) {
            java.util.regex.Matcher m = LETTERS.matcher(token);
            StringBuilder letters = new StringBuilder();
            while (m.find()) letters.append(m.group());
            if (letters.isEmpty()) continue;          // numbers such as "2" or "#12" are fine
            words++;
            String w = letters.toString();
            boolean noVowel = w.length() > 3 && !w.matches(".*[aeiouy].*");
            boolean strange = noVowel || w.length() > 25 || CONSONANT_RUN.matcher(w).find()
                    || REPEATED_CHUNK.matcher(w).find() || KEYBOARD.matcher(w).find() || MIXED.matcher(token).find()
                    || (token.length() > 6 && token.chars().filter(c -> !Character.isLetterOrDigit(c)).count() > 3);
            if (strange) odd++;
        }
        if (tooManySymbols || words == 0 || odd * 2 >= words) {
            String what = field.equals("description")
                    ? "Please describe the hazard in clear words, for example \"Deep pothole beside the school gate\"."
                    : "Please type the " + label(field) + " in clear words.";
            throw ApiException.badRequest("UNCLEAR_TEXT", what, field);
        }
        return value;
    }

    /**
     * QA (Mari, revision D): the display name, kept apart from the @username. 2–40 letters and spaces (dots,
     * hyphens and apostrophes allowed), readable, and not posing as the moderator.
     */
    public static String displayName(String value) {
        String v = required(cleanText(value), "displayName").replaceAll("\\s+", " ");
        if (!DISPLAY_NAME.matcher(v).matches()) {
            throw ApiException.badRequest("INVALID_DISPLAY_NAME",
                    "Use 2–40 letters and spaces for your display name (dots, hyphens and apostrophes are fine), for example \"Sara Cruz\".", "displayName");
        }
        String lower = v.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("admin") || lower.contains("moderator") || lower.contains("pinpoint")) {
            throw ApiException.badRequest("RESERVED_DISPLAY_NAME", "That name is reserved. Use your own name.", "displayName");
        }
        readable(v, "displayName");
        return v;
    }

    /**
     * QA (Mari, revision D): the street part of a resident's address must look like an address, not random letters
     * such as "ightyi". It needs a house, block or lot number or a street word (St, Ave, Purok, Subd…), a street
     * name, readable words, and no barangay or city (those come from the list).
     */
    public static String street(String value) {
        String v = required(cleanText(value), "street").replaceAll("\\s+", " ");
        meaningful(v, "street");
        maxLength(v, 100, "street", "Street");
        if (!STREET_CHARS.matcher(v).matches()) {
            throw ApiException.badRequest("INVALID_STREET",
                    "Use letters, numbers, spaces and . , # - / only in your street.", "street");
        }
        if (STREET_AREA.matcher(v).find()) {
            throw ApiException.badRequest("STREET_HAS_AREA",
                    "Type only your house number and street here. Choose your barangay from the list.", "street");
        }
        if (v.length() < 4 || !v.matches("(?s).*\\p{L}{2,}.*") || !STREET_HINT.matcher(v).find()) {
            throw ApiException.badRequest("INVALID_STREET",
                    "Please enter your house number and street, for example \"12 Rizal St\" or \"Blk 3 Lot 5, Pacita Complex\".", "street");
        }
        readable(v, "street");
        return v;
    }

    public static String email(String value) {
        String v = required(value, "email").toLowerCase();
        if (v.length() > 120 || !EMAIL.matcher(v).matches()) {
            throw ApiException.badRequest("INVALID_EMAIL", "Please enter a valid email address.", "email");
        }
        return v;
    }

    /** 3–20 letters, numbers, dots or underscores, starting with a letter. Shown publicly instead of the email. */
    public static String username(String value) {
        String v = required(value, "username");
        if (!USERNAME.matcher(v).matches()) {
            throw ApiException.badRequest("INVALID_USERNAME",
                    "Use 3–20 letters, numbers, dots or underscores, starting with a letter.", "username");
        }
        String lower = v.toLowerCase();
        if (lower.contains("admin") || lower.contains("moderator") || lower.contains("pinpoint")) {
            throw ApiException.badRequest("RESERVED_USERNAME", "That username is reserved. Choose another one.", "username");
        }
        return v;
    }

    /** Symbols that count toward the password rule (QA, Josh): ! @ # $ % & * _ - + / */
    public static final String PASSWORD_SYMBOLS = "!@#$%&*_-+/";
    public static final int PASSWORD_MAX = 64;

    /**
     * Password rule (QA, Josh): at least 8 characters (no 12-character cap any more), with at least one uppercase
     * letter, one lowercase letter, one number and one symbol from {@link #PASSWORD_SYMBOLS}. The 64-character cap
     * only guards the server against absurd input.
     */
    public static String password(String value, String field) {
        if (value == null || value.isEmpty()) throw empty(field);
        if (value.length() < 8) throw ApiException.badRequest("PASSWORD_LENGTH", "Use at least 8 characters.", field);
        if (value.length() > PASSWORD_MAX) {
            throw ApiException.badRequest("PASSWORD_LENGTH", "Use " + PASSWORD_MAX + " characters or fewer.", field);
        }
        if (value.chars().noneMatch(Character::isUpperCase)) {
            throw ApiException.badRequest("PASSWORD_UPPER", "Include at least one uppercase letter (A–Z).", field);
        }
        if (value.chars().noneMatch(Character::isLowerCase)) {
            throw ApiException.badRequest("PASSWORD_LOWER", "Include at least one lowercase letter (a–z).", field);
        }
        if (value.chars().noneMatch(Character::isDigit)) {
            throw ApiException.badRequest("PASSWORD_NUMBER", "Include at least one number.", field);
        }
        if (value.chars().noneMatch(c -> PASSWORD_SYMBOLS.indexOf(c) >= 0)) {
            throw ApiException.badRequest("PASSWORD_SPECIAL", "Include at least one of these symbols: ! @ # $ % & * _ - + /", field);
        }
        return value;
    }

    public static String maxLength(String value, int max, String field, String label) {
        if (value != null && value.length() > max) {
            throw ApiException.badRequest("TOO_LONG", label + " can be up to " + max + " characters.", field);
        }
        return value;
    }

    public static String minLength(String value, int min, String field, String label) {
        if (value == null || value.length() < min) {
            throw ApiException.badRequest("TOO_SHORT", label + " needs at least " + min + " characters.", field);
        }
        return value;
    }

    public static void coordinates(Double lat, Double lng) {
        if (lat == null || lng == null || lat.isNaN() || lng.isNaN()
                || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            throw ApiException.badRequest("LOCATION_REQUIRED",
                    "Place the pin on the map or use your current location.", "location");
        }
    }

    /** Accepts only http(s) links with a real host, for the News Link feature. */
    public static String url(String value) {
        String v = required(value, "url");
        if (v.length() > 500) throw ApiException.badRequest("INVALID_URL", "That link is too long.", "url");
        try {
            URI uri = new URI(v);
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null || !uri.getHost().contains(".")) {
                throw new IllegalArgumentException();
            }
            return uri.toString();
        } catch (Exception e) {
            throw ApiException.badRequest("INVALID_URL", "Paste a full link that starts with https://", "url");
        }
    }

    /** Collapses whitespace runs and strips control characters from free text. */
    public static String cleanText(String value) {
        if (value == null) return null;
        StringBuilder sb = new StringBuilder();
        for (char c : value.toCharArray()) {
            if (c == '\n' || c == '\t' || c >= 0x20) sb.append(c == '\t' ? ' ' : c);
        }
        return sb.toString().replaceAll("[ ]{2,}", " ").replaceAll("\n{3,}", "\n\n").trim();
    }
}
