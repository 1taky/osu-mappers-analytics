package ua.osusync;

import com.fasterxml.jackson.databind.JsonNode;
import ua.osusync.Mappers.Jsonb;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class Db implements AutoCloseable {
    private final Connection c;

    public Db(String url, String user, String password) throws SQLException {
        c = DriverManager.getConnection(url, user, password);
        c.setAutoCommit(false);
    }

    @Override
    public void close() throws SQLException { c.close(); }

    private static final List<String> BASE_TABLES = List.of("ua_mappers", "osu_users", "beatmapsets", "osu_user_beatmapsets");

    private void checkBaseTables() throws SQLException {
        List<String> missing = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT to_regclass(?) IS NOT NULL")) {
            for (String t : BASE_TABLES) {
                ps.setString(1, "public." + t);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    if (!rs.getBoolean(1)) missing.add(t);
                }
            }
        }
        c.rollback();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("У базі \"" + c.getCatalog() + "\" (схема public) немає таблиць з дампу: " + missing
                    + ".\n  1) Завантажте дамп у цю базу: psql -U <користувач> -d " + c.getCatalog() + " -f <файл_дампу>.sql"
                    + "\n  2) Або вкажіть правильну базу в DB_URL (зараз підключення до \"" + c.getCatalog() + "\").");
        }
    }

    public void migrate() throws SQLException, IOException {
        checkBaseTables();
        try (var in = Db.class.getResourceAsStream("/schema.sql"); Statement st = c.createStatement()) {
            st.execute(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            c.commit();
        }
    }

    public List<Long> usersToLoad(Integer limit) throws SQLException {
        return ids("SELECT m.osu_user_id FROM ua_mappers m LEFT JOIN osu_users u USING (osu_user_id) "
                + "WHERE u.profile_synced_at IS NULL ORDER BY m.osu_user_id" + (limit != null ? " LIMIT " + limit : ""));
    }

    public void saveUser(long id, JsonNode user) throws SQLException {
        inTx(() -> {
            upsert("osu_users", List.of("osu_user_id"), Mappers.user(id, user), true);

            upsert("osu_user_snapshots", List.of("osu_user_id", "snapshot_date"), Mappers.userSnapshot(id, user), false);
        });
    }

    public int startRefresh() throws SQLException {
        int[] n = new int[1];
        inTx(() -> {
            try (Statement st = c.createStatement()) {
                n[0] = st.executeUpdate("UPDATE osu_users u SET profile_synced_at = NULL, maps_synced_at = NULL "
                        + "WHERE NOT EXISTS (SELECT 1 FROM osu_user_snapshots s "
                        + "WHERE s.osu_user_id = u.osu_user_id AND s.snapshot_date = current_date)");
            }
        });
        return n[0];
    }

    public record UserCounts(long userId, Map<String, Integer> counts) {}

    public List<UserCounts> usersWithoutMaps(Integer limit) throws SQLException {
        String sql = "SELECT osu_user_id, ranked_beatmapset_count, loved_beatmapset_count, pending_beatmapset_count, "
                + "graveyard_beatmapset_count, guest_beatmapset_count FROM osu_users "
                + "WHERE profile_synced_at IS NOT NULL AND maps_synced_at IS NULL ORDER BY osu_user_id"
                + (limit != null ? " LIMIT " + limit : "");
        String[] kinds = {"ranked", "loved", "pending", "graveyard", "guest"};
        List<UserCounts> out = new ArrayList<>();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                Map<String, Integer> counts = new LinkedHashMap<>();
                for (int i = 0; i < kinds.length; i++) {
                    int v = rs.getInt(i + 2);
                    counts.put(kinds[i], rs.wasNull() ? null : v);
                }
                out.add(new UserCounts(rs.getLong(1), counts));
            }
        }
        c.rollback();
        return out;
    }

    public List<Long> saveSets(long userId, String kind, List<JsonNode> sets) throws SQLException {
        List<Long> saved = new ArrayList<>();
        inTx(() -> {
            for (JsonNode s : sets) {
                Map<String, Object> set = Mappers.beatmapset(s);
                Long setId = (Long) set.get("osu_beatmapset_id");
                if (setId == null) continue;
                upsert("beatmapsets", List.of("osu_beatmapset_id"), set, true);
                upsert("beatmapset_snapshots", List.of("osu_beatmapset_id", "snapshot_date"), Mappers.setSnapshot(s), false);

                JsonNode beatmaps = J.node(s, "beatmaps");
                if (beatmaps != null && beatmaps.isArray()) {
                    for (JsonNode b : beatmaps) {
                        Map<String, Object> bm = Mappers.beatmap(b, setId, false);
                        if (bm.get("osu_beatmap_id") != null) upsert("beatmaps", List.of("osu_beatmap_id"), bm, true);
                    }
                }
                Map<String, Object> link = new LinkedHashMap<>();
                link.put("osu_user_id", userId);
                link.put("kind", kind);
                link.put("osu_beatmapset_id", setId);
                upsert("osu_user_beatmapsets", List.of("osu_user_id", "kind", "osu_beatmapset_id"), link, true);
                saved.add(setId);
            }
        });
        return saved;
    }

    public void markMapsSynced(long userId) throws SQLException {
        inTx(() -> run("UPDATE osu_users SET maps_synced_at = now(), updated_at = now() WHERE osu_user_id = ?", userId));
    }

    public List<Long> beatmapsToLoad(Integer limit) throws SQLException {
        return ids("SELECT osu_beatmap_id FROM beatmaps WHERE details_fetched_at IS NULL ORDER BY osu_beatmap_id"
                + (limit != null ? " LIMIT " + limit : ""));
    }

    public void saveBeatmapDetails(long id, JsonNode b) throws SQLException {
        inTx(() -> {
            Map<String, Object> m = Mappers.beatmap(b, null, true);
            m.remove("osu_beatmap_id");
            if (m.get("osu_beatmapset_id") == null) m.remove("osu_beatmapset_id");
            List<Object> params = new ArrayList<>(m.values());
            params.add(id);
            run(updateSql("beatmaps", "osu_beatmap_id", m), params.toArray());
        });
    }

    public void markBeatmapMissing(long id) throws SQLException {
        inTx(() -> run("UPDATE beatmaps SET details_fetched_at = now(), updated_at = now() WHERE osu_beatmap_id = ?", id));
    }

    static String upsertSql(String table, List<String> pk, Map<String, Object> values, boolean touchUpdatedAt) {
        List<String> cols = new ArrayList<>(values.keySet());
        List<String> sets = new ArrayList<>();
        for (String col : cols) if (!pk.contains(col)) sets.add(col + " = EXCLUDED." + col);
        if (touchUpdatedAt) sets.add("updated_at = now()");
        return "INSERT INTO " + table + " (" + String.join(", ", cols) + ") VALUES ("
                + cols.stream().map(x -> "?").collect(Collectors.joining(", ")) + ") ON CONFLICT ("
                + String.join(", ", pk) + ") DO UPDATE SET " + String.join(", ", sets);
    }

    static String updateSql(String table, String pkCol, Map<String, Object> values) {
        return "UPDATE " + table + " SET "
                + values.keySet().stream().map(k -> k + " = ?").collect(Collectors.joining(", "))
                + ", updated_at = now() WHERE " + pkCol + " = ?";
    }

    private void upsert(String table, List<String> pk, Map<String, Object> values, boolean touch) throws SQLException {
        run(upsertSql(table, pk, values, touch), values.values().toArray());
    }

    private void run(String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) bind(ps, i + 1, params[i]);
            ps.executeUpdate();
        }
    }

    private List<Long> ids(String sql) throws SQLException {
        List<Long> out = new ArrayList<>();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) out.add(rs.getLong(1));
        }
        c.rollback();
        return out;
    }

    private interface Work { void run() throws SQLException; }

    private void inTx(Work w) throws SQLException {
        try {
            w.run();
            c.commit();
        } catch (SQLException | RuntimeException e) {
            c.rollback();
            throw e;
        }
    }

    private void bind(PreparedStatement ps, int i, Object v) throws SQLException {
        switch (v) {
            case null -> ps.setNull(i, Types.NULL);
            case Jsonb j -> ps.setObject(i, j.json(), Types.OTHER);
            case OffsetDateTime t -> ps.setObject(i, t);
            default -> ps.setObject(i, v);
        }
    }
}
