package com.pinpoint.service;

import java.util.Map;

/**
 * Inbox messages in English and Filipino. A notification is written in its recipient's language,
 * so the Inbox matches the language chosen in Settings (QA: language consistency).
 */
public final class Messages {
    private static final Map<String, String[]> TEXT = Map.ofEntries(
            Map.entry("verified", new String[] {
                    "Your report {code} ({title}) was verified and is now on the public map.",
                    "Na-verify ang iyong report {code} ({title}) at nasa pampublikong mapa na."}),
            Map.entry("rejected", new String[] {
                    "Your report {code} was not approved: {reason}",
                    "Hindi tinanggap ang iyong report {code}: {reason}"}),
            Map.entry("rejectedNote", new String[] {
                    "Your report {code} was not approved: {reason} Note: {note}",
                    "Hindi tinanggap ang iyong report {code}: {reason} Paalala: {note}"}),
            Map.entry("resolved", new String[] {
                    "{official} was tagged as resolving your report {code}.",
                    "Na-tag ang {official} bilang nag-ayos ng iyong report {code}."}),
            Map.entry("inProgress", new String[] {
                    "Your report {code} is now in progress.",
                    "Inaayos na ang iyong report {code}."}),
            Map.entry("reopened", new String[] {
                    "Your report {code} was reopened.",
                    "Binuksan ulit ang iyong report {code}."}),
            Map.entry("editedByModerator", new String[] {
                    "A moderator edited your report {code}. Reason: {reason}",
                    "In-edit ng moderator ang iyong report {code}. Dahilan: {reason}"}),
            Map.entry("editedForReview", new String[] {
                    "A moderator edited your report {code}. It is back in review.",
                    "In-edit ng moderator ang iyong report {code}. Sinusuri itong muli."}),
            Map.entry("deletedByYou", new String[] {
                    "You deleted your report {code} ({title}).",
                    "Binura mo ang iyong report {code} ({title})."}),
            Map.entry("deletedByModerator", new String[] {
                    "A moderator removed your report {code} ({title}). Reason: {reason}",
                    "Inalis ng moderator ang iyong report {code} ({title}). Dahilan: {reason}"}),
            Map.entry("reaction", new String[] {
                    "{user} reacted to your report {code}.",
                    "Nag-react si {user} sa iyong report {code}."}),
            Map.entry("comment", new String[] {
                    "{user} commented on your report {code}: \"{text}\"",
                    "Nagkomento si {user} sa iyong report {code}: \"{text}\""}),
            Map.entry("news", new String[] {
                    "{user} shared a news link on your report {code}.",
                    "Nagbahagi si {user} ng news link sa iyong report {code}."}));

    private Messages() { }

    /** Fills a message: {@code text("fil", "verified", "code", "PP-1048", "title", "Lubak")}. */
    public static String text(String language, String key, String... pairs) {
        String[] both = TEXT.get(key);
        if (both == null) throw new IllegalArgumentException("Unknown message: " + key);
        String s = "fil".equals(language) ? both[1] : both[0];
        for (int i = 0; i + 1 < pairs.length; i += 2) s = s.replace("{" + pairs[i] + "}", pairs[i + 1]);
        return s;
    }
}
