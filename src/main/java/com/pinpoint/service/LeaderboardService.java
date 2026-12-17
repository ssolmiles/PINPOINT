package com.pinpoint.service;

import com.pinpoint.db.Database;
import com.pinpoint.http.ApiException;
import com.pinpoint.model.Official;
import com.pinpoint.model.Progress;
import com.pinpoint.model.Report;
import com.pinpoint.util.Json;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Module F: Accountability Leaderboard — top 10 responding officials by Day, Week or Month. */
public class LeaderboardService {
    public static final String LEADER = "Community leader";
    public static final String RESPONDER = "Community responder";

    private final Database db;

    public LeaderboardService(Database db) {
        this.db = db;
    }

    private static final class Tally {
        Official official;
        int resolutions;
        long totalDays;
        boolean sample;
    }

    /** One official's record for a period: rank (null when unranked), resolved and still-pending tagged reports. */
    public record OfficialRecord(Official official, Integer rank, String period, List<Report> resolved, List<Report> pending) {
        public String badge() { return rank != null && rank == 1 ? LEADER : RESPONDER; }
    }

    public static String period(String raw) {
        String p = raw == null || raw.isBlank() ? "week" : raw.toLowerCase();
        if (!List.of("day", "week", "month").contains(p)) {
            throw ApiException.badRequest("INVALID_PERIOD", "Choose Day, Week or Month.", "period");
        }
        return p;
    }

    private static long since(String period) {
        long days = switch (period) { case "day" -> 1; case "week" -> 7; default -> 30; };
        return System.currentTimeMillis() - days * Hazard.DAY_MS;
    }

    private static boolean resolvedBy(Report r, long officialId, long since) {
        return r.isPublic() && r.progress == Progress.RESOLVED && r.resolvedByOfficialId != null
                && r.resolvedByOfficialId == officialId && r.resolvedAt >= since;
    }

    /** Officials ordered by resolutions (then faster average fix, then name). Hidden officials are left out. */
    private List<Tally> ranking(String period) {
        long since = since(period);
        Map<Long, Tally> byOfficial = new LinkedHashMap<>();
        for (Report r : db.reports) {
            if (r.resolvedByOfficialId == null || !resolvedBy(r, r.resolvedByOfficialId, since)) continue;
            Official o = db.officialById(r.resolvedByOfficialId).orElse(null);
            if (o == null || o.hidden) continue;
            Tally t = byOfficial.computeIfAbsent(o.id, k -> new Tally());
            t.official = o;
            t.resolutions++;
            t.totalDays += Math.max(0, (r.resolvedAt - r.createdAt) / Hazard.DAY_MS);
            t.sample |= r.sample;
        }
        List<Tally> sorted = new ArrayList<>(byOfficial.values());
        sorted.sort(Comparator.comparingInt((Tally t) -> t.resolutions).reversed()
                .thenComparingDouble(t -> (double) t.totalDays / t.resolutions)
                .thenComparing(t -> t.official.name));
        return sorted;
    }

    /** The board; a moderator also gets the officials hidden from it, so they can be shown again. */
    public Map<String, Object> top(String rawPeriod, boolean moderator) {
        String period = period(rawPeriod);
        List<Object> rows = new ArrayList<>();
        boolean sample = false;
        int rank = 0;
        for (Tally t : ranking(period)) {
            if (++rank > 10) break;
            sample |= t.sample;
            rows.add(Json.obj(
                    "rank", rank,
                    "officialId", t.official.id,
                    "name", t.official.name,
                    "position", t.official.position,
                    "description", t.official.description, "descriptionFil", t.official.descriptionFil,
                    "resolutions", t.resolutions,
                    "avgDaysToResolve", Math.round((double) t.totalDays / t.resolutions * 10) / 10.0,
                    "badge", rank == 1 ? LEADER : RESPONDER));
        }
        Map<String, Object> out = Json.obj("period", period, "rows", rows, "sample", sample);
        if (moderator) {
            List<Object> hidden = new ArrayList<>();
            for (Official o : db.officials) if (o.hidden) hidden.add(Json.obj("officialId", o.id, "name", o.name, "position", o.position));
            out.put("hidden", hidden);
        }
        return out;
    }

    public OfficialRecord official(long id, String rawPeriod) {
        String period = period(rawPeriod);
        Official o = db.officialById(id).orElseThrow(() -> ApiException.notFound("That official could not be found."));
        List<Tally> ranking = ranking(period);
        Integer rank = null;
        for (int i = 0; i < ranking.size() && i < 10; i++) if (ranking.get(i).official.id == id) rank = i + 1;
        long since = since(period);
        Comparator<Report> newest = Comparator.comparingLong((Report r) -> r.updatedAt).reversed();
        List<Report> resolved = db.reports.stream().filter(r -> resolvedBy(r, id, since)).sorted(newest).toList();
        List<Report> pending = db.reports.stream()
                .filter(r -> r.isPublic() && r.progress != Progress.RESOLVED && r.taggedOfficialIds.contains(id))
                .sorted(newest).toList();
        return new OfficialRecord(o, rank, period, resolved, pending);
    }
}
