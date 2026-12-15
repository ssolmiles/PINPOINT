package com.pinpoint.service;

import com.pinpoint.http.ApiException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Automated profanity filter for reports, comments and news-link titles.
 *
 * Words come from config/profanity-words.txt (one per line, English and Filipino), so moderators can
 * extend the list without recompiling. Text is normalised first so simple tricks such as "g4go",
 * "B.0.B.O" or "p u t a n g i n a" are still caught. Short words are only matched as whole words to
 * avoid flagging innocent words that merely contain them.
 */
public class ProfanityFilter {
    private static final List<String> FALLBACK = List.of(
            "fuck", "shit", "bitch", "asshole", "bastard", "dick", "cunt", "motherfucker",
            "putangina", "tangina", "puta", "gago", "gaga", "ulol", "bobo", "tarantado",
            "punyeta", "leche", "pakyu", "kupal", "hinayupak", "tanginamo");

    private final Set<String> words = new HashSet<>();

    public ProfanityFilter(Path file) {
        try {
            if (file != null && Files.exists(file)) {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    String w = normalise(line.trim());
                    if (!w.isEmpty() && !line.trim().startsWith("#")) words.add(w);
                }
            }
        } catch (IOException e) {
            System.err.println("[profanity] Could not read " + file + ", using the built-in list.");
        }
        if (words.isEmpty()) for (String w : FALLBACK) words.add(normalise(w));
    }

    public boolean containsProfanity(String text) {
        if (text == null || text.isBlank()) return false;
        String lower = text.toLowerCase(Locale.ROOT);

        // 1) Whole-word check on normalised tokens.
        for (String token : lower.split("[\\s,;:!?\"()\\[\\]{}/\\\\]+")) {
            String t = normalise(token);
            if (!t.isEmpty() && (words.contains(t) || words.contains(squeeze(t)))) return true;
        }
        // 2) Spaced-out or dotted long words ("p u t a n g i n a"): join everything and look for long entries.
        String joined = normalise(lower);
        String squeezed = squeeze(joined);
        for (String w : words) {
            if (w.length() >= 6 && (joined.contains(w) || squeezed.contains(w))) return true;
        }
        return false;
    }

    /** Throws a friendly validation error naming the field, used by every submission path. */
    public void check(String text, String field, String label) {
        if (containsProfanity(text)) {
            throw ApiException.badRequest("PROFANITY",
                    "Please remove offensive language from the " + label + ".", field);
        }
    }

    /** Lowercase, undo common letter substitutions and drop everything that is not a letter. */
    static String normalise(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) {
            char m = switch (c) {
                case '0' -> 'o';
                case '1', '!', '|' -> 'i';
                case '3' -> 'e';
                case '4', '@' -> 'a';
                case '5', '$' -> 's';
                case '7' -> 't';
                case '8' -> 'b';
                default -> c;
            };
            if (Character.isLetter(m)) sb.append(m);
        }
        return sb.toString();
    }

    /** "gaaaago" -> "gago". */
    static String squeeze(String s) {
        StringBuilder sb = new StringBuilder();
        char prev = 0;
        for (char c : s.toCharArray()) {
            if (c != prev) sb.append(c);
            prev = c;
        }
        return sb.toString();
    }
}
