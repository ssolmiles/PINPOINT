package com.pinpoint.db;

import com.pinpoint.util.Json;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * MySQL storage (QA, Josh: connect to a MySQL database). One table per collection: the columns people query and
 * read in MySQL Workbench (email, role, report code, status, barangay text, coordinates, dates…) plus a {@code doc}
 * JSON column with the whole record, which is what PINPOINT reads back, so no field is ever lost. Tagged officials
 * are also kept in the report_officials link table.
 *
 * Each save runs in one transaction and only writes rows that changed since the last save, and deletes rows that
 * are gone. On the first start against an empty database, the existing data/pinpoint-db.json is imported.
 *
 * Needs MySQL Connector/J on the classpath (lib/mysql-connector-j-*.jar; run.bat and run.sh add it).
 * Tables are created when missing; db/mysql/schema.sql has the same statements for reference.
 */
public final class MySqlStore implements Store {

    /** The schema, also in db/mysql/schema.sql. utf8mb4 so Filipino text and emoji survive. */
    static final String[] SCHEMA = {
            """
            CREATE TABLE IF NOT EXISTS pp_meta (
              name  VARCHAR(40) PRIMARY KEY,
              value BIGINT      NOT NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci""",
            """
            CREATE TABLE IF NOT EXISTS users (
              id          BIGINT       PRIMARY KEY,
              email       VARCHAR(254) NOT NULL,
              username    VARCHAR(60)  NULL,
              role        VARCHAR(16)  NOT NULL,
              official_id BIGINT       NULL,
              suspended   BOOLEAN      NOT NULL DEFAULT FALSE,
              created_at  BIGINT       NOT NULL,
              doc         JSON         NOT NULL,
              UNIQUE KEY uq_users_email (email),
              KEY ix_users_role (role)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci""",
            """
            CREATE TABLE IF NOT EXISTS officials (
              id       BIGINT       PRIMARY KEY,
              name     VARCHAR(160) NOT NULL,
              position VARCHAR(200) NULL,
              barangay VARCHAR(60)  NULL,
              hidden   BOOLEAN      NOT NULL DEFAULT FALSE,
              doc      JSON         NOT NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci""",
            """
            CREATE TABLE IF NOT EXISTS reports (
              id                      BIGINT       PRIMARY KEY,
              code                    VARCHAR(20)  NOT NULL,
              owner_id                BIGINT       NOT NULL,
              category                VARCHAR(30)  NULL,
              title                   VARCHAR(200) NULL,
              location_text           VARCHAR(300) NULL,
              lat                     DOUBLE       NULL,
              lng                     DOUBLE       NULL,
              status                  VARCHAR(20)  NULL,
              progress                VARCHAR(20)  NULL,
              created_at              BIGINT       NULL,
              updated_at              BIGINT       NULL,
              verified_at             BIGINT       NULL,
              resolved_at             BIGINT       NULL,
              resolved_by_official_id BIGINT       NULL,
              doc                     JSON         NOT NULL,
              UNIQUE KEY uq_reports_code (code),
              KEY ix_reports_owner (owner_id),
              KEY ix_reports_stage (status, progress)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci""",
            """
            CREATE TABLE IF NOT EXISTS report_officials (
              report_id   BIGINT NOT NULL,
              official_id BIGINT NOT NULL,
              PRIMARY KEY (report_id, official_id),
              KEY ix_report_officials_official (official_id)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci""",
            """
            CREATE TABLE IF NOT EXISTS comments (
              id         BIGINT        PRIMARY KEY,
              report_id  BIGINT        NOT NULL,
              user_id    BIGINT        NOT NULL,
              text       VARCHAR(1000) NULL,
              created_at BIGINT        NULL,
              deleted    BOOLEAN       NOT NULL DEFAULT FALSE,
              doc        JSON          NOT NULL,
              KEY ix_comments_report (report_id)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci""",
            """
            CREATE TABLE IF NOT EXISTS reactions (
              report_id  BIGINT      NOT NULL,
              user_id    BIGINT      NOT NULL,
              type       VARCHAR(20) NOT NULL,
              created_at BIGINT      NULL,
              doc        JSON        NOT NULL,
              PRIMARY KEY (report_id, user_id, type)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci""",
            """
            CREATE TABLE IF NOT EXISTS notifications (
              id         BIGINT      PRIMARY KEY,
              user_id    BIGINT      NOT NULL,
              type       VARCHAR(20) NULL,
              report_id  BIGINT      NULL,
              is_read    BOOLEAN     NOT NULL DEFAULT FALSE,
              created_at BIGINT      NULL,
              doc        JSON        NOT NULL,
              KEY ix_notifications_user (user_id, is_read)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci""",
            """
            CREATE TABLE IF NOT EXISTS audit_log (
              id        BIGINT       PRIMARY KEY,
              at        BIGINT       NOT NULL,
              actor_id  BIGINT       NOT NULL,
              role      VARCHAR(10)  NULL,
              action    VARCHAR(30)  NOT NULL,
              report_id BIGINT       NULL,
              user_id   BIGINT       NULL,
              detail    VARCHAR(400) NULL,
              doc       JSON         NOT NULL,
              KEY ix_audit_at (at),
              KEY ix_audit_role (role)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci"""
    };

    /** A column filled from the record map. */
    private record Col(String name, Function<Map<String, Object>, Object> value) { }

    /** A collection's table: its snapshot key, primary key (as text, for the change check), columns, load order. */
    private record Table(String name, String snapshotKey, Function<Map<String, Object>, String> key, String[] keyCols,
                         List<Col> cols, String orderBy) { }

    private static Col c(String name, String field) {
        return new Col(name, m -> m.get(field));
    }

    private static Col text(String name, String field, int max) {
        return new Col(name, m -> {
            Object v = m.get(field);
            if (v == null) return null;
            String s = v.toString();
            return s.length() > max ? s.substring(0, max) : s;
        });
    }

    private static final List<Table> TABLES = List.of(
            new Table("users", "users", m -> String.valueOf(m.get("id")), new String[] {"id"}, List.of(
                    c("id", "id"), text("email", "email", 254), text("username", "username", 60), c("role", "role"),
                    c("official_id", "officialId"), c("suspended", "suspended"), c("created_at", "createdAt")), "id"),
            new Table("officials", "officials", m -> String.valueOf(m.get("id")), new String[] {"id"}, List.of(
                    c("id", "id"), text("name", "name", 160), text("position", "position", 200), c("barangay", "barangay"),
                    c("hidden", "hidden")), "id"),
            new Table("reports", "reports", m -> String.valueOf(m.get("id")), new String[] {"id"}, List.of(
                    c("id", "id"), c("code", "code"), c("owner_id", "ownerId"), c("category", "category"),
                    text("title", "title", 200), text("location_text", "locationText", 300), c("lat", "lat"), c("lng", "lng"),
                    c("status", "status"), c("progress", "progress"), c("created_at", "createdAt"), c("updated_at", "updatedAt"),
                    c("verified_at", "verifiedAt"), c("resolved_at", "resolvedAt"),
                    c("resolved_by_official_id", "resolvedByOfficialId")), "id"),
            new Table("comments", "comments", m -> String.valueOf(m.get("id")), new String[] {"id"}, List.of(
                    c("id", "id"), c("report_id", "reportId"), c("user_id", "userId"), text("text", "text", 1000),
                    c("created_at", "createdAt"), c("deleted", "deleted")), "id"),
            new Table("reactions", "reactions", m -> m.get("reportId") + ":" + m.get("userId") + ":" + m.get("type"),
                    new String[] {"report_id", "user_id", "type"}, List.of(
                    c("report_id", "reportId"), c("user_id", "userId"), c("type", "type"), c("created_at", "createdAt")),
                    "created_at, report_id, user_id"),
            new Table("notifications", "notifications", m -> String.valueOf(m.get("id")), new String[] {"id"}, List.of(
                    c("id", "id"), c("user_id", "userId"), c("type", "type"), c("report_id", "reportId"), c("is_read", "read"),
                    c("created_at", "createdAt")), "id"),
            new Table("audit_log", "audit", m -> String.valueOf(m.get("id")), new String[] {"id"}, List.of(
                    c("id", "id"), c("at", "at"), c("actor_id", "actorId"), c("role", "role"), c("action", "action"),
                    c("report_id", "reportId"), c("user_id", "userId"), text("detail", "detail", 400)), "id"));

    private final String url;
    private final String user;
    private final String password;
    private final JsonFileStore importFrom;
    private Connection conn;
    /** What each row held after the last successful save: table, then key, then the record as JSON text. */
    private final Map<String, Map<String, String>> saved = new HashMap<>();
    private final Map<String, Long> savedCounters = new HashMap<>();

    public MySqlStore(String url, String user, String password, JsonFileStore importFrom) {
        this.url = url;
        this.user = user;
        this.password = password == null ? "" : password;
        this.importFrom = importFrom;
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("db.type=mysql needs MySQL Connector/J on the classpath "
                    + "(lib/mysql-connector-j-9.7.0.jar). Start PINPOINT with run.bat or run.sh, which add it.");
        }
    }

    private Connection connection() throws SQLException {
        if (conn == null || !conn.isValid(2)) {
            if (conn != null) try { conn.close(); } catch (SQLException ignored) { /* reconnecting */ }
            conn = DriverManager.getConnection(url, user, password);
            conn.setAutoCommit(false);
            conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
        }
        return conn;
    }

    @Override
    public Map<String, Object> load() throws IOException {
        try {
            Connection cn = connection();
            try (Statement st = cn.createStatement()) {
                for (String ddl : SCHEMA) st.execute(ddl);
            }
            cn.commit();
            if (isEmpty(cn)) {
                Map<String, Object> old = importFrom == null ? null : importFrom.load();
                if (old != null) {
                    save(old);
                    System.out.println("[db] Imported " + Json.list(old, "users").size() + " accounts and "
                            + Json.list(old, "reports").size() + " reports from " + importFrom.file() + " into MySQL.");
                    return old;
                }
                return null;
            }
            return read(cn);
        } catch (SQLException e) {
            throw new IOException(hint(e), e);
        }
    }

    private static boolean isEmpty(Connection cn) throws SQLException {
        try (Statement st = cn.createStatement();
             ResultSet rs = st.executeQuery("SELECT (SELECT COUNT(*) FROM pp_meta) + (SELECT COUNT(*) FROM users)")) {
            rs.next();
            return rs.getLong(1) == 0;
        }
    }

    private Map<String, Object> read(Connection cn) throws SQLException {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        Map<String, Object> counters = new LinkedHashMap<>();
        try (Statement st = cn.createStatement(); ResultSet rs = st.executeQuery("SELECT name, value FROM pp_meta")) {
            while (rs.next()) counters.put(rs.getString(1), rs.getLong(2));
        }
        snapshot.put("version", 1);
        snapshot.put("counters", counters);
        for (Table t : TABLES) {
            List<Object> rows = new ArrayList<>();
            try (Statement st = cn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT doc FROM " + t.name + " ORDER BY " + t.orderBy)) {
                while (rs.next()) rows.add(Json.parse(rs.getString(1)));
            }
            snapshot.put(t.snapshotKey, rows);
        }
        cn.commit();
        return snapshot;
    }

    @Override
    public void baseline(Map<String, Object> snapshot) {
        remember(snapshot);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void save(Map<String, Object> snapshot) {
        Map<String, Map<String, String>> next = new HashMap<>();
        try {
            Connection cn = connection();
            try {
                Map<String, Object> counters = (Map<String, Object>) snapshot.get("counters");
                if (counters != null) {
                    try (PreparedStatement ps = cn.prepareStatement(
                            "INSERT INTO pp_meta (name, value) VALUES (?, ?) ON DUPLICATE KEY UPDATE value = VALUES(value)")) {
                        for (Map.Entry<String, Object> e : counters.entrySet()) {
                            long v = ((Number) e.getValue()).longValue();
                            if (Long.valueOf(v).equals(savedCounters.get(e.getKey()))) continue;
                            ps.setString(1, e.getKey());
                            ps.setLong(2, v);
                            ps.addBatch();
                        }
                        ps.executeBatch();
                    }
                }
                for (Table t : TABLES) next.put(t.name, write(cn, t, Json.list(snapshot, t.snapshotKey)));
                cn.commit();
            } catch (SQLException | RuntimeException e) {
                try { cn.rollback(); } catch (SQLException ignored) { /* already failing */ }
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not save to MySQL: " + hint(e), e);
        }
        saved.clear();
        saved.putAll(next);
        rememberCounters(snapshot);
    }

    /** Upserts changed rows of one table and deletes rows that are gone; returns the table's new saved state. */
    private Map<String, String> write(Connection cn, Table t, List<Map<String, Object>> rows) throws SQLException {
        Map<String, String> before = saved.getOrDefault(t.name, Map.of());
        Map<String, String> now = new LinkedHashMap<>();
        List<Map<String, Object>> changed = new ArrayList<>();
        for (Map<String, Object> m : rows) {
            String key = t.key.apply(m);
            String doc = Json.write(m);
            now.put(key, doc);
            if (!doc.equals(before.get(key))) changed.add(m);
        }
        if (!changed.isEmpty()) {
            StringBuilder cols = new StringBuilder();
            StringBuilder marks = new StringBuilder();
            StringBuilder upd = new StringBuilder();
            for (Col col : t.cols) {
                cols.append(col.name).append(", ");
                marks.append("?, ");
                upd.append(col.name).append(" = VALUES(").append(col.name).append("), ");
            }
            String sql = "INSERT INTO " + t.name + " (" + cols + "doc) VALUES (" + marks + "CAST(? AS JSON)) "
                    + "ON DUPLICATE KEY UPDATE " + upd + "doc = VALUES(doc)";
            try (PreparedStatement ps = cn.prepareStatement(sql)) {
                for (Map<String, Object> m : changed) {
                    int i = 1;
                    for (Col col : t.cols) bind(ps, i++, col.value.apply(m));
                    ps.setString(i, now.get(t.key.apply(m)));
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            if (t.name.equals("reports")) linkOfficials(cn, changed);
        }
        Set<String> gone = new HashSet<>(before.keySet());
        gone.removeAll(now.keySet());
        if (!gone.isEmpty()) {
            StringBuilder where = new StringBuilder();
            for (String k : t.keyCols) where.append(where.length() == 0 ? "" : " AND ").append(k).append(" = ?");
            try (PreparedStatement ps = cn.prepareStatement("DELETE FROM " + t.name + " WHERE " + where)) {
                for (String key : gone) {
                    String[] parts = key.split(":", -1);
                    for (int i = 0; i < t.keyCols.length; i++) {
                        if (t.keyCols[i].equals("type")) ps.setString(i + 1, parts[i]);
                        else ps.setLong(i + 1, Long.parseLong(parts[i]));
                    }
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            if (t.name.equals("reports")) {
                try (PreparedStatement ps = cn.prepareStatement("DELETE FROM report_officials WHERE report_id = ?")) {
                    for (String key : gone) { ps.setLong(1, Long.parseLong(key)); ps.addBatch(); }
                    ps.executeBatch();
                }
            }
        }
        return now;
    }

    /** report_officials mirrors each changed report's tagged officials. */
    private static void linkOfficials(Connection cn, List<Map<String, Object>> reports) throws SQLException {
        try (PreparedStatement del = cn.prepareStatement("DELETE FROM report_officials WHERE report_id = ?");
             PreparedStatement ins = cn.prepareStatement("INSERT IGNORE INTO report_officials (report_id, official_id) VALUES (?, ?)")) {
            for (Map<String, Object> r : reports) {
                long id = ((Number) r.get("id")).longValue();
                del.setLong(1, id);
                del.addBatch();
                if (r.get("taggedOfficialIds") instanceof List<?> ids) {
                    for (Object o : ids) {
                        if (!(o instanceof Number n)) continue;
                        ins.setLong(1, id);
                        ins.setLong(2, n.longValue());
                        ins.addBatch();
                    }
                }
            }
            del.executeBatch();
            ins.executeBatch();
        }
    }

    private static void bind(PreparedStatement ps, int i, Object v) throws SQLException {
        if (v == null) ps.setNull(i, Types.NULL);
        else if (v instanceof Boolean b) ps.setBoolean(i, b);
        else if (v instanceof Double d) ps.setDouble(i, d);
        else if (v instanceof Float f) ps.setDouble(i, f);
        else if (v instanceof Number n) ps.setLong(i, n.longValue());
        else ps.setString(i, v.toString());   // enums and text
    }

    private void remember(Map<String, Object> snapshot) {
        saved.clear();
        for (Table t : TABLES) {
            Map<String, String> rows = new LinkedHashMap<>();
            for (Map<String, Object> m : Json.list(snapshot, t.snapshotKey)) rows.put(t.key.apply(m), Json.write(m));
            saved.put(t.name, rows);
        }
        rememberCounters(snapshot);
    }

    @SuppressWarnings("unchecked")
    private void rememberCounters(Map<String, Object> snapshot) {
        savedCounters.clear();
        if (snapshot.get("counters") instanceof Map<?, ?> c) {
            for (Map.Entry<String, Object> e : ((Map<String, Object>) c).entrySet()) {
                savedCounters.put(e.getKey(), ((Number) e.getValue()).longValue());
            }
        }
    }

    private String hint(SQLException e) {
        String m = e.getMessage();
        if (e.getErrorCode() == 1045) return m + " Check db.user and db.password in config/pinpoint.properties.";
        if (e.getErrorCode() == 1049) return m + " Create the database first: run db/mysql/setup.sql as the MySQL root user.";
        if ("08S01".equals(e.getSQLState()) || (m != null && m.contains("Communications link failure"))) {
            return "Cannot reach MySQL at " + url + ". Is the MySQL service running? (" + m + ")";
        }
        return m;
    }

    @Override
    public String describe() {
        return "MySQL " + url.replaceAll("(?i)password=[^&]*", "password=***");
    }
}
