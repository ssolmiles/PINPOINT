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
            Map.entry("resolvedProof", new String[] {
                    "{official} fixed your report {code}. The admin checked the proof photo, and it is now resolved.",
                    "Inayos ng {official} ang iyong report {code}. Nasuri ng admin ang larawang patunay, at resolved na ito."}),
            Map.entry("notResolved", new String[] {
                    "Your report {code} is not resolved yet: {reason}",
                    "Hindi pa naaayos ang iyong report {code}: {reason}"}),
            Map.entry("workStarted", new String[] {
                    "{official} started work on your report {code}.",
                    "Sinimulan na ng {official} ang pag-aayos sa iyong report {code}."}),
            Map.entry("taggedVerified", new String[] {
                    "A verified report was tagged to you: {code} ({title}). Open Tasks to start work.",
                    "May na-verify na report na naka-tag sa iyo: {code} ({title}). Buksan ang Mga Gawain para simulan."}),
            Map.entry("assigned", new String[] {
                    "The PINPOINT admin assigned report {code} ({title}) to you.",
                    "Itinalaga sa iyo ng PINPOINT admin ang report {code} ({title})."}),
            Map.entry("proofSubmitted", new String[] {
                    "{official} sent proof that report {code} is fixed. Please review it.",
                    "Nagpadala ang {official} ng patunay na naayos na ang report {code}. Pakisuri ito."}),
            Map.entry("proofApproved", new String[] {
                    "Your proof for report {code} was approved. The report is now resolved and counts on the leaderboard.",
                    "Tinanggap ang iyong patunay para sa report {code}. Resolved na ito at bilang na sa leaderboard."}),
            Map.entry("proofDeclined", new String[] {
                    "Your proof for report {code} was not accepted: {reason} Please fix it and send a new photo.",
                    "Hindi tinanggap ang iyong patunay para sa report {code}: {reason} Pakiayos at magpadala ng bagong larawan."}),
            Map.entry("reopenedNotResolved", new String[] {
                    "Report {code} was reopened as not resolved: {reason} Please check it and send new proof.",
                    "Binuksan ulit ang report {code} bilang hindi pa naaayos: {reason} Pakisuri at magpadala ng bagong patunay."}),
            Map.entry("newReport", new String[] {
                    "{user} submitted report {code} ({title}). It is waiting for review.",
                    "Nagsumite si {user} ng report {code} ({title}). Naghihintay ito ng pagsusuri."}),
            Map.entry("reportEdited", new String[] {
                    "{user} edited report {code} ({title}). It is back in review.",
                    "In-edit ni {user} ang report {code} ({title}). Sinusuri itong muli."}),
            Map.entry("deletedByOwner", new String[] {
                    "{user} deleted report {code} ({title}), so it left your tasks.",
                    "Binura ni {user} ang report {code} ({title}), kaya wala na ito sa iyong mga gawain."}),
            Map.entry("removedTagged", new String[] {
                    "The admin removed report {code} ({title}) that was tagged to you. Reason: {reason}",
                    "Inalis ng admin ang report {code} ({title}) na naka-tag sa iyo. Dahilan: {reason}"}),
            Map.entry("commentTagged", new String[] {
                    "{user} commented on report {code}, which is tagged to you: \"{text}\"",
                    "Nagkomento si {user} sa report {code} na naka-tag sa iyo: \"{text}\""}),
            Map.entry("workStartedAdmin", new String[] {
                    "{official} started work on report {code}.",
                    "Sinimulan na ng {official} ang pag-aayos sa report {code}."}),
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
