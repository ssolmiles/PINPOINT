package com.pinpoint.service;

import com.pinpoint.db.Database;
import com.pinpoint.http.ApiException;
import com.pinpoint.model.HazardLevel;
import com.pinpoint.model.Official;
import com.pinpoint.model.Progress;
import com.pinpoint.model.Report;
import com.pinpoint.util.Json;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Module F: Accountability Leaderboard. The main board ranks the officials who resolved the most reports. Three more
 * boards (QA, Josh) rank officials by the reports tagged to them that are still Unresolved, In progress or Long
 * unresolved, so the public can see where reports are waiting. Every board shows a Top 10 for a period (Day, Week,
 * Month, All time) or a chosen date range.
 */
public class LeaderboardService {
    public static final String LEADER = "Community leader";
    public static final String RESPONDER = "Community responder";
    public static final List<String> BOARDS = List.of("resolved", "unresolved", "inProgress", "long");
    public static final List<String> PERIODS = List.of("day", "week", "month", "all", "custom");
    /** Dates in a range are days in San Pedro, Laguna. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Manila");

    private final Database db;
    private final int longUnresolvedDays;

    public LeaderboardService(Database db, int longUnresolvedDays) {
        this.db = db;
        this.longUnresolvedDays = longUnresolvedDays;
    }

    /** A time window: [from, to) in epoch milliseconds, with the dates it was chosen from (custom ranges). */
    public record Range(String period, long from, long to, String fromDate, String toDate) {
        boolean contains(long t) { return t >= from && t < to; }
    }

    private static final class Tally {
        Official official;
        int count;
        long totalDays;
        long oldestDays;
        boolean sample;
    }

    /** One official's record for a range: rank on the resolved board (null when unranked), resolved and pending reports. */
    public record OfficialRecord(Official official, Integer rank, Range range, List<Report> resolved, List<Report> pending) {
        public String badge() { return rank != null && rank == 1 ? LEADER : RESPONDER; }
        public String period() { return range.period(); }
    }

    public static String board(String raw) {
        String b = raw == null || raw.isBlank() ? "resolved" : raw;
        if (!BOARDS.contains(b)) throw ApiException.badRequest("INVALID_BOARD", "Choose a leaderboard from the list.", "board");
        return b;
    }

    /**
     * The window for a period, or for a custom date range (from / to as yyyy-mm-dd, either may be empty).
     * Open-report boards default to All time; the resolved board to Day, as before.
     */
    public static Range range(String rawPeriod, String fromRaw, String toRaw, String defaultPeriod) {
        boolean hasDates = notBlank(fromRaw) || notBlank(toRaw);
        String p = notBlank(rawPeriod) ? rawPeriod.toLowerCase() : hasDates ? "custom" : defaultPeriod;
        if (!PERIODS.contains(p)) throw ApiException.badRequest("INVALID_PERIOD", "Choose Day, Week, Month, All time or a date range.", "period");
        long now = System.currentTimeMillis();
        return switch (p) {
            case "day" -> new Range(p, now - Hazard.DAY_MS, Long.MAX_VALUE, null, null);
            case "week" -> new Range(p, now - 7 * Hazard.DAY_MS, Long.MAX_VALUE, null, null);
            case "month" -> new Range(p, now - 30 * Hazard.DAY_MS, Long.MAX_VALUE, null, null);
            case "all" -> new Range(p, Long.MIN_VALUE, Long.MAX_VALUE, null, null);
            default -> {
                LocalDate from = date(fromRaw, "from");
                LocalDate to = date(toRaw, "to");
                if (from == null && to == null) {
                    throw ApiException.badRequest("EMPTY_FIELDS", "Choose a start date, an end date or both.", "from");
                }
                if (from != null && to != null && from.isAfter(to)) {
                    throw ApiException.badRequest("DATE_ORDER", "The start date must be on or before the end date.", "from");
                }
                long start = from == null ? Long.MIN_VALUE : from.atStartOfDay(ZONE).toInstant().toEpochMilli();
                long end = to == null ? Long.MAX_VALUE : to.plusDays(1).atStartOfDay(ZONE).toInstant().toEpochMilli();
                yield new Range(p, start, end, from == null ? null : from.toString(), to == null ? null : to.toString());
            }
        };
    }

    private static boolean notBlank(String s) { return s != null && !s.isBlank(); }

    private static LocalDate date(String raw, String field) {
        if (!notBlank(raw)) return null;
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("INVALID_DATE", "Choose a valid date.", field);
        }
    }

    private static boolean resolvedBy(Report r, long officialId, Range range) {
        return r.isPublic() && r.progress == Progress.RESOLVED && r.resolvedByOfficialId != null
                && r.resolvedByOfficialId == officialId && range.contains(r.resolvedAt);
    }

    /** Officials ordered by resolutions in the range (then faster average fix, then name). Hidden officials are left out. */
    private List<Tally> resolvedRanking(Range range) {
        Map<Long, Tally> byOfficial = new LinkedHashMap<>();
        for (Report r : db.reports) {
            if (r.resolvedByOfficialId == null || !resolvedBy(r, r.resolvedByOfficialId, range)) continue;
            Official o = db.officialById(r.resolvedByOfficialId).orElse(null);
            if (o == null || o.hidden) continue;
            add(byOfficial, o, Math.max(0, (r.resolvedAt - r.createdAt) / Hazard.DAY_MS), r.sample);
        }
        List<Tally> sorted = new ArrayList<>(byOfficial.values());
        sorted.sort(Comparator.comparingInt((Tally t) -> t.count).reversed()
                .thenComparingDouble(t -> (double) t.totalDays / t.count)
                .thenComparing(t -> t.official.name));
        return sorted;
    }

    /**
     * Officials ordered by how many reports tagged to them are in a state (Unresolved, In progress, Long unresolved)
     * among the reports submitted in the range; then the longest total wait, then name. A report tagged to two
     * officials counts for both.
     */
    private List<Tally> openRanking(String board, Range range) {
        long now = System.currentTimeMillis();
        HazardLevel want = switch (board) {
            case "unresolved" -> HazardLevel.UNRESOLVED;
            case "inProgress" -> HazardLevel.IN_PROGRESS;
            default -> HazardLevel.LONG_UNRESOLVED;
        };
        Predicate<Report> inState = r -> r.isPublic() && range.contains(r.createdAt)
                && Hazard.level(r, now, longUnresolvedDays) == want;
        Map<Long, Tally> byOfficial = new LinkedHashMap<>();
        for (Report r : db.reports) {
            if (!inState.test(r)) continue;
            long age = Hazard.ageDays(r, now);
            for (long oid : r.taggedOfficialIds) {
                Official o = db.officialById(oid).orElse(null);
                if (o == null || o.hidden) continue;
                add(byOfficial, o, age, r.sample);
            }
        }
        List<Tally> sorted = new ArrayList<>(byOfficial.values());
        sorted.sort(Comparator.comparingInt((Tally t) -> t.count).reversed()
                .thenComparing(Comparator.comparingLong((Tally t) -> t.totalDays).reversed())
                .thenComparing(t -> t.official.name));
        return sorted;
    }

    private static void add(Map<Long, Tally> byOfficial, Official o, long days, boolean sample) {
        Tally t = byOfficial.computeIfAbsent(o.id, k -> new Tally());
        t.official = o;
        t.count++;
        t.totalDays += days;
        t.oldestDays = Math.max(t.oldestDays, days);
        t.sample |= sample;
    }

    /** A board's Top 10; a moderator also gets the officials hidden from the boards, so they can be shown again. */
    public Map<String, Object> top(String rawBoard, String rawPeriod, String from, String to, boolean moderator) {
        String board = board(rawBoard);
        Range range = range(rawPeriod, from, to, "resolved".equals(board) ? "day" : "all");
        List<Tally> ranking = "resolved".equals(board) ? resolvedRanking(range) : openRanking(board, range);
        List<Object> rows = new ArrayList<>();
        boolean sample = false;
        int rank = 0;
        for (Tally t : ranking) {
            if (++rank > 10) break;
            sample |= t.sample;
            rows.add(Json.obj(
                    "rank", rank,
                    "officialId", t.official.id,
                    "name", t.official.name,
                    "position", t.official.position,
                    "description", t.official.description, "descriptionFil", t.official.descriptionFil,
                    "count", t.count,
                    "resolutions", "resolved".equals(board) ? t.count : 0,
                    "avgDays", Math.round((double) t.totalDays / t.count * 10) / 10.0,
                    "avgDaysToResolve", Math.round((double) t.totalDays / t.count * 10) / 10.0,
                    "oldestDays", t.oldestDays,
                    "badge", "resolved".equals(board) ? (rank == 1 ? LEADER : RESPONDER) : null));
        }
        Map<String, Object> out = Json.obj("board", board, "period", range.period(), "from", range.fromDate(), "to", range.toDate(),
                "rows", rows, "sample", sample, "boards", counts(range));
        if (moderator) {
            List<Object> hidden = new ArrayList<>();
            for (Official o : db.officials) if (o.hidden) hidden.add(Json.obj("officialId", o.id, "name", o.name, "position", o.position));
            out.put("hidden", hidden);
        }
        return out;
    }

    /** How many officials each board ranks for this range (shown on the board tabs). */
    private Map<String, Object> counts(Range range) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("resolved", Math.min(10, resolvedRanking(range).size()));
        for (String b : List.of("unresolved", "inProgress", "long")) m.put(b, Math.min(10, openRanking(b, range).size()));
        return m;
    }

    public OfficialRecord official(long id, String rawPeriod, String from, String to) {
        Range range = range(rawPeriod, from, to, "day");
        Official o = db.officialById(id).orElseThrow(() -> ApiException.notFound("That official could not be found."));
        List<Tally> ranking = resolvedRanking(range);
        Integer rank = null;
        for (int i = 0; i < ranking.size() && i < 10; i++) if (ranking.get(i).official.id == id) rank = i + 1;
        Comparator<Report> newest = Comparator.comparingLong((Report r) -> r.updatedAt).reversed();
        List<Report> resolved = db.reports.stream().filter(r -> resolvedBy(r, id, range)).sorted(newest).toList();
        List<Report> pending = db.reports.stream()
                .filter(r -> r.isPublic() && r.progress != Progress.RESOLVED && r.taggedOfficialIds.contains(id))
                .sorted(newest).toList();
        return new OfficialRecord(o, rank, range, resolved, pending);
    }
}
