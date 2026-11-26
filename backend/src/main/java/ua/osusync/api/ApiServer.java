package ua.osusync.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

public final class ApiServer {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int DEFAULT_LIMIT = 20, MAX_LIMIT = 100;
    private static final List<String> KINDS = List.of("ranked", "loved", "pending", "graveyard", "guest");

    private static final Map<Integer, String> GENRES = Map.ofEntries(
            Map.entry(1, "Unspecified"), Map.entry(2, "Video Game"), Map.entry(3, "Anime"), Map.entry(4, "Rock"),
            Map.entry(5, "Pop"), Map.entry(6, "Other"), Map.entry(7, "Novelty"), Map.entry(9, "Hip Hop"),
            Map.entry(10, "Electronic"), Map.entry(11, "Metal"), Map.entry(12, "Classical"),
            Map.entry(13, "Folk"), Map.entry(14, "Jazz"));
    private static final Map<Integer, String> LANGUAGES = Map.ofEntries(
            Map.entry(1, "Unspecified"), Map.entry(2, "English"), Map.entry(3, "Japanese"), Map.entry(4, "Chinese"),
            Map.entry(5, "Instrumental"), Map.entry(6, "Korean"), Map.entry(7, "French"), Map.entry(8, "German"),
            Map.entry(9, "Swedish"), Map.entry(10, "Spanish"), Map.entry(11, "Italian"), Map.entry(12, "Russian"),
            Map.entry(13, "Polish"), Map.entry(14, "Other"));

    private static final String MAPPER_STATS = """
            WITH own AS (
                SELECT ub.osu_user_id,
                       count(*) FILTER (WHERE ub.kind = 'ranked') AS ranked_sets,
                       count(*) AS total_sets,
                       coalesce(sum(s.play_count), 0) AS total_plays,
                       coalesce(sum(s.favourite_count), 0) AS total_favourites
                FROM osu_user_beatmapsets ub JOIN beatmapsets s USING (osu_beatmapset_id)
                WHERE ub.kind IN ('ranked', 'loved', 'pending', 'graveyard')
                GROUP BY ub.osu_user_id
            ), diffs AS (
                SELECT b.user_id, count(*) AS diffs,
                       round(avg(b.difficulty_rating)::numeric, 2) AS avg_stars,
                       count(*) FILTER (WHERE s.user_id IS DISTINCT FROM b.user_id) AS guest_diffs
                FROM beatmaps b JOIN beatmapsets s USING (osu_beatmapset_id)
                GROUP BY b.user_id
            ), ms AS (
                SELECT u.osu_user_id, u.username, u.country_code, u.avatar_url, u.join_date,
                       coalesce(u.follower_count, 0) AS follower_count,
                       coalesce(u.kudosu_total, 0) AS kudosu_total,
                       coalesce((u.raw->>'nominated_beatmapset_count')::int, 0) AS nominated_count,
                       coalesce(o.ranked_sets, 0) AS ranked_sets,
                       coalesce(d.guest_diffs, 0) AS guest_diffs,
                       coalesce(o.total_sets, 0) AS total_sets,
                       coalesce(o.total_plays, 0) AS total_plays,
                       coalesce(o.total_favourites, 0) AS total_favourites,
                       coalesce(d.diffs, 0) AS diffs, d.avg_stars
                FROM osu_users u
                LEFT JOIN own o ON o.osu_user_id = u.osu_user_id
                LEFT JOIN diffs d ON d.user_id = u.osu_user_id
                WHERE u.username IS NOT NULL
            )
            """;

    static final class ApiError extends RuntimeException {
        final int status;
        ApiError(int status, String message) { super(message); this.status = status; }
    }

    private final Dao dao;
    private final int port;
    private HttpServer server;

    public ApiServer(Dao dao, int port) {
        this.dao = dao;
        this.port = port;
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
        System.out.println("API запущено: http://localhost:" + port + "/api/health   (зупинка: Ctrl+C)");
    }

    public void stop() { if (server != null) server.stop(0); }

    private void handle(HttpExchange ex) throws IOException {
        long t0 = System.nanoTime();
        int status = 200;
        String body;
        try {
            addCors(ex);
            if (ex.getRequestMethod().equals("OPTIONS")) {
                status = 204;
                ex.sendResponseHeaders(204, -1);
                ex.close();
                return;
            }
            if (!ex.getRequestMethod().equals("GET")) throw new ApiError(405, "Дозволено лише GET");
            String path = ex.getRequestURI().getRawPath();
            body = JSON.writeValueAsString(route(path, parseQuery(ex.getRequestURI().getRawQuery())));
        } catch (ApiError e) {
            status = e.status;
            body = error(e.getMessage());
        } catch (Exception e) {
            status = 500;
            e.printStackTrace();
            body = error("Внутрішня помилка сервера");
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
        System.out.printf("%s %s -> %d (%d мс)%n", ex.getRequestMethod(), ex.getRequestURI(), status,
                (System.nanoTime() - t0) / 1_000_000);
    }

    private static void addCors(HttpExchange ex) {
        var h = ex.getResponseHeaders();
        h.set("Access-Control-Allow-Origin", "*");
        h.set("Access-Control-Allow-Methods", "GET, OPTIONS");
        h.set("Access-Control-Allow-Headers", "Content-Type");
    }

    private static String error(String message) {
        ObjectNode n = JSON.createObjectNode();
        n.put("error", message);
        return n.toString();
    }

    static Map<String, String> parseQuery(String raw) {
        Map<String, String> q = new HashMap<>();
        if (raw == null || raw.isEmpty()) return q;
        for (String pair : raw.split("&")) {
            if (pair.isEmpty()) continue;
            int i = pair.indexOf('=');
            String k = i < 0 ? pair : pair.substring(0, i);
            String v = i < 0 ? "" : pair.substring(i + 1);
            q.put(URLDecoder.decode(k, StandardCharsets.UTF_8), URLDecoder.decode(v, StandardCharsets.UTF_8));
        }
        return q;
    }

    JsonNode route(String path, Map<String, String> q) throws Exception {
        String[] s = path.replaceAll("^/+|/+$", "").split("/");
        if (s.length == 1 && s[0].isEmpty()) return index();
        if (!s[0].equals("api")) throw new ApiError(404, "Не знайдено");
        int n = s.length;

        if (n == 2 && s[1].equals("health")) return health();
        if (n == 2 && s[1].equals("overview")) return overview();
        if (n == 3 && s[1].equals("analytics") && s[2].equals("global")) return globalAnalytics();

        if (s[1].equals("mappers")) {
            if (n == 2) return mappers(q);
            long id = id(s[2]);
            if (n == 3) return mapper(id);
            if (n == 4) {
                switch (s[3]) {
                    case "stats": return mapperStats(id);
                    case "analytics": return mapperAnalytics(id);
                    case "beatmapsets": return mapperBeatmapsets(id, q);
                    case "activity": return mapperActivity(id);
                    case "history": return mapperHistory(id, q);
                    default: break;
                }
            }
        }
        if (s[1].equals("beatmapsets") && n == 3) return beatmapset(id(s[2]));
        if (s[1].equals("leaderboards") && n == 3) return leaderboard(s[2], q);
        throw new ApiError(404, "Не знайдено");
    }

    private JsonNode index() {
        ObjectNode o = JSON.createObjectNode();
        o.put("name", "osu! UA mappers API");
        o.put("docs", "docs/API.md");
        ArrayNode a = o.putArray("endpoints");
        for (String e : List.of("/api/health", "/api/overview", "/api/mappers", "/api/mappers/{id}",
                "/api/mappers/{id}/stats", "/api/mappers/{id}/analytics", "/api/mappers/{id}/beatmapsets",
                "/api/mappers/{id}/activity", "/api/analytics/global",
                "/api/mappers/{id}/history", "/api/beatmapsets/{id}",
                "/api/leaderboards/{ranked|popular|followers|kudosu|guest|hardest-maps|popular-sets|pp|growth}")) a.add(e);
        return o;
    }

    private JsonNode health() {
        ObjectNode o = JSON.createObjectNode();
        try {
            rows("SELECT 1 AS ok");
            o.put("status", "ok");
            o.put("db", true);
            return o;
        } catch (Exception e) {
            throw new ApiError(503, "База даних недоступна");
        }
    }

    private JsonNode overview() throws Exception {
        return one("""
                SELECT (SELECT count(*) FROM ua_mappers)                              AS mappers_total,
                       (SELECT count(*) FROM osu_users WHERE username IS NOT NULL)    AS mappers_loaded,
                       (SELECT count(*) FROM beatmapsets)                             AS beatmapsets,
                       (SELECT count(*) FROM beatmaps)                                AS beatmaps,
                       (SELECT max(profile_synced_at) FROM osu_users)                 AS last_profile_sync,
                       (SELECT min(snapshot_date) FROM osu_user_snapshots)            AS first_snapshot_date,
                       (SELECT max(snapshot_date) FROM osu_user_snapshots)            AS last_snapshot_date
                """);
    }

    private JsonNode mappers(Map<String, String> q) throws Exception {
        int limit = intParam(q, "limit", DEFAULT_LIMIT, 1, MAX_LIMIT);
        int offset = intParam(q, "offset", 0, 0, Integer.MAX_VALUE);

        String sort = q.getOrDefault("sort", "ranked");
        String column = switch (sort) {
            case "ranked" -> "ranked_sets";
            case "guest" -> "guest_diffs";
            case "sets" -> "total_sets";
            case "plays" -> "total_plays";
            case "favourites" -> "total_favourites";
            case "followers" -> "follower_count";
            case "diffs" -> "diffs";
            case "avg_stars" -> "avg_stars";
            case "username" -> "lower(username)";
            case "joined" -> "join_date";
            default -> throw new ApiError(400,
                    "sort: ranked | guest | sets | plays | favourites | followers | diffs | avg_stars | username | joined");
        };
        String order = q.getOrDefault("order", sort.equals("username") ? "asc" : "desc").toLowerCase();
        if (!order.equals("asc") && !order.equals("desc")) throw new ApiError(400, "order: asc | desc");

        List<Object> p = new ArrayList<>();
        String where = "TRUE";
        String text = q.get("q");
        if (text != null && !text.isBlank()) {
            String match = q.getOrDefault("match", "prefix");
            if (!match.equals("prefix") && !match.equals("contains")) throw new ApiError(400, "match: prefix | contains");
            String esc = text.trim().toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            where = "lower(username) LIKE ? ESCAPE '\\'";
            p.add(match.equals("prefix") ? esc + "%" : "%" + esc + "%");
        }
        String sql = MAPPER_STATS + """
                SELECT osu_user_id, username, country_code, avatar_url, follower_count,
                       ranked_sets, guest_diffs, total_sets, total_plays, total_favourites, diffs, avg_stars,
                       count(*) OVER () AS total_count
                FROM ms
                WHERE %s
                ORDER BY %s %s NULLS LAST, osu_user_id
                LIMIT ? OFFSET ?
                """.formatted(where, column, order.toUpperCase());
        p.add(limit);
        p.add(offset);
        ArrayNode items = rows(sql, p.toArray());

        long total;
        if (items.isEmpty()) {
            List<Object> cp = new ArrayList<>(p.subList(0, p.size() - 2));
            total = one(MAPPER_STATS + "SELECT count(*) AS c FROM ms WHERE " + where, cp.toArray()).get("c").asLong();
        } else {
            total = items.get(0).get("total_count").asLong();
        }
        items.forEach(i -> ((ObjectNode) i).remove("total_count"));
        return page(total, limit, offset, items);
    }

    private JsonNode mapper(long id) throws Exception {
        ArrayNode r = rows("""
                SELECT osu_user_id, username, country_code, avatar_url,
                       raw->'cover'->>'url' AS cover_url, raw->>'title' AS title, raw->>'title_url' AS title_url,
                       raw->>'profile_colour' AS profile_colour,
                       join_date, last_visit, is_active, is_supporter, playmode, location, interests,
                       discord, twitter, website, post_count, kudosu_total, page,
                       coalesce(raw->'groups', groups, '[]'::jsonb) AS groups,
                       coalesce(raw->'badges', '[]'::jsonb) AS badges,
                       coalesce(raw->'previous_usernames', '[]'::jsonb) AS previous_usernames,
                       account_history, follower_count, mapping_follower_count,
                       coalesce((raw->>'nominated_beatmapset_count')::int, 0) AS nominated_beatmapset_count,
                       favourite_beatmapset_count, beatmap_playcounts_count, profile_synced_at
                FROM osu_users WHERE osu_user_id = ? AND username IS NOT NULL
                """, id);
        if (r.isEmpty()) throw new ApiError(404, "Мапера не знайдено (або його профіль ще не завантажено)");
        ObjectNode out = (ObjectNode) r.get(0);

        ObjectNode counts = JSON.createObjectNode();
        long all = 0;
        for (JsonNode k : rows("SELECT kind, count(*) AS n FROM osu_user_beatmapsets WHERE osu_user_id = ? GROUP BY kind", id)) {
            counts.put(k.get("kind").asText(), k.get("n").asLong());
            all += k.get("n").asLong();
        }
        for (String k : KINDS) if (!counts.has(k)) counts.put(k, 0);
        counts.put("all", all);
        out.set("set_counts", counts);

        ArrayNode snap = rows("""
                SELECT snapshot_date, pp, global_rank, country_rank, play_count, hit_accuracy
                FROM osu_user_snapshots WHERE osu_user_id = ? ORDER BY snapshot_date DESC LIMIT 1
                """, id);
        out.set("latest_snapshot", snap.isEmpty() ? null : snap.get(0));
        return out;
    }

    private JsonNode mapperStats(long id) throws Exception {
        requireMapper(id);
        ObjectNode out = JSON.createObjectNode();

        ObjectNode comp = (ObjectNode) one("""
                SELECT
                  (SELECT count(*) FROM osu_user_beatmapsets WHERE osu_user_id = ?)                       AS all_sets,
                  (SELECT count(*) FROM osu_user_beatmapsets WHERE osu_user_id = ? AND kind = 'ranked')    AS ranked,
                  (SELECT count(*) FROM osu_user_beatmapsets WHERE osu_user_id = ? AND kind = 'loved')     AS loved,
                  (SELECT count(*) FROM osu_user_beatmapsets WHERE osu_user_id = ? AND kind = 'guest')     AS guest,
                  (SELECT count(*) FROM osu_user_beatmapsets WHERE osu_user_id = ? AND kind = 'graveyard') AS graveyard,
                  (SELECT count(*) FROM osu_user_beatmapsets WHERE osu_user_id = ? AND kind = 'pending')   AS pending,
                  (SELECT coalesce((raw->>'nominated_beatmapset_count')::int, 0) FROM osu_users WHERE osu_user_id = ?) AS nominated,
                  (SELECT count(*) FROM beatmaps WHERE user_id = ?)                                        AS diffs
                """, id, id, id, id, id, id, id, id);
        JsonNode dates = one("""
                SELECT min(s.submitted_date) AS first_submitted,
                       min(s.ranked_date) FILTER (WHERE s.status IN ('ranked', 'approved')) AS first_ranked,
                       min(s.ranked_date) FILTER (WHERE s.status = 'loved') AS first_loved
                FROM osu_user_beatmapsets ub JOIN beatmapsets s USING (osu_beatmapset_id)
                WHERE ub.osu_user_id = ? AND ub.kind IN ('ranked', 'loved', 'pending', 'graveyard')
                """, id);
        comp.setAll((ObjectNode) dates);
        comp.put("favourite_genre", topName("genre_id", GENRES, id));
        comp.put("main_language", topName("language_id", LANGUAGES, id));
        out.set("composition", comp);

        ArrayNode params = JSON.createArrayNode();
        String m = "m AS (SELECT * FROM beatmaps WHERE user_id = ?)";
        String[][] cols = {
                {"stars", "difficulty_rating"}, {"bpm", "bpm"}, {"length", "total_length"}, {"drain_length", "hit_length"},
                {"ar", "ar"}, {"cs", "cs"}, {"od", "accuracy"}, {"hp", "drain"}, {"max_combo", "max_combo"},
                {"objects", "(count_circles + count_sliders + count_spinners)"}, {"circles", "count_circles"},
                {"sliders", "count_sliders"}, {"spinners", "count_spinners"}, {"passcount", "passcount"},
                {"playcount", "playcount"}};
        StringBuilder sb = new StringBuilder("WITH " + m + " ");
        for (int i = 0; i < cols.length; i++) {
            if (i > 0) sb.append(" UNION ALL ");
            sb.append("SELECT '").append(cols[i][0]).append("' AS key, ").append(i).append(" AS ord, ")
              .append("round(min(").append(cols[i][1]).append(")::numeric, 2) AS min, ")
              .append("round(avg(").append(cols[i][1]).append(")::numeric, 2) AS avg, ")
              .append("round(max(").append(cols[i][1]).append(")::numeric, 2) AS max FROM m");
        }
        sb.append(" ORDER BY ord");
        for (JsonNode row : rows(sb.toString(), id)) {
            ObjectNode o = (ObjectNode) row.deepCopy();
            o.remove("ord");
            params.add(o);
        }
        out.set("params", params);

        ObjectNode act = (ObjectNode) one("""
                SELECT count(*) AS sets, coalesce(sum(s.play_count), 0) AS total_plays,
                       coalesce(sum(s.favourite_count), 0) AS total_favourites,
                       round(avg(nullif((s.raw->>'rating')::numeric, 0)), 2) AS avg_rating,
                       round(avg(s.play_count)) AS avg_plays_per_set,
                       round(avg(s.favourite_count), 1) AS avg_favourites_per_set,
                       round(100.0 * sum(s.favourite_count) / nullif(sum(s.play_count), 0), 3) AS favourites_per_100_plays,
                       round(100.0 * count(*) FILTER (WHERE s.status IN ('ranked', 'approved', 'loved'))
                             / nullif(count(*), 0), 1) AS ranked_loved_percent
                FROM osu_user_beatmapsets ub JOIN beatmapsets s USING (osu_beatmapset_id)
                WHERE ub.osu_user_id = ? AND ub.kind IN ('ranked', 'loved', 'pending', 'graveyard')
                """, id);
        act.put("kudosu", one("SELECT coalesce(kudosu_total, 0) AS k FROM osu_users WHERE osu_user_id = ?", id).get("k").asLong());
        out.set("activity", act);

        JsonNode rk = one(MAPPER_STATS + """
                SELECT * FROM (
                    SELECT osu_user_id, count(*) OVER () AS mappers,
                           follower_count, rank() OVER (ORDER BY follower_count DESC) AS r_followers,
                           ranked_sets, rank() OVER (ORDER BY ranked_sets DESC) AS r_ranked,
                           guest_diffs, rank() OVER (ORDER BY guest_diffs DESC) AS r_guest,
                           total_plays, rank() OVER (ORDER BY total_plays DESC) AS r_plays,
                           total_favourites, rank() OVER (ORDER BY total_favourites DESC) AS r_favourites,
                           kudosu_total, rank() OVER (ORDER BY kudosu_total DESC) AS r_kudosu,
                           nominated_count, rank() OVER (ORDER BY nominated_count DESC) AS r_nominated
                    FROM ms) x
                WHERE osu_user_id = ?
                """, id);
        ObjectNode ranks = JSON.createObjectNode();
        ranks.put("mappers", rk.path("mappers").asLong());
        for (String[] k : new String[][]{{"followers", "follower_count", "r_followers"}, {"ranked", "ranked_sets", "r_ranked"},
                {"guest", "guest_diffs", "r_guest"}, {"plays", "total_plays", "r_plays"},
                {"favourites", "total_favourites", "r_favourites"}, {"kudosu", "kudosu_total", "r_kudosu"},
                {"nominated", "nominated_count", "r_nominated"}}) {
            ObjectNode o = ranks.putObject(k[0]);
            long value = rk.path(k[1]).asLong();
            o.put("value", value);
            if (value > 0) o.put("rank", rk.path(k[2]).asLong()); else o.putNull("rank");
        }
        out.set("ranks", ranks);
        return out;
    }

    private String topName(String column, Map<Integer, String> names, long id) throws Exception {
        JsonNode r = one("SELECT s." + column + " AS v FROM osu_user_beatmapsets ub JOIN beatmapsets s USING (osu_beatmapset_id) "
                + "WHERE ub.osu_user_id = ? AND ub.kind IN ('ranked', 'loved', 'pending', 'graveyard') "
                + "AND s." + column + " IS NOT NULL AND s." + column + " <> 1 GROUP BY 1 ORDER BY count(*) DESC, 1 LIMIT 1", id);
        return r.has("v") ? names.getOrDefault(r.get("v").asInt(), "Other") : null;
    }

    private JsonNode mapperAnalytics(long id) throws Exception {
        requireMapper(id);
        ObjectNode out = JSON.createObjectNode();
        out.set("stars_histogram", starsHistogram("user_id = ?", id));

        out.set("sets_by_status", rows("""
                SELECT s.status, count(*) AS sets
                FROM osu_user_beatmapsets ub JOIN beatmapsets s USING (osu_beatmapset_id)
                WHERE ub.osu_user_id = ? AND ub.kind IN ('ranked', 'loved', 'pending', 'graveyard')
                GROUP BY 1 ORDER BY 2 DESC
                """, id));
        out.set("guest_sets_by_status", rows("""
                SELECT s.status, count(*) AS sets
                FROM osu_user_beatmapsets ub JOIN beatmapsets s USING (osu_beatmapset_id)
                WHERE ub.osu_user_id = ? AND ub.kind = 'guest'
                GROUP BY 1 ORDER BY 2 DESC
                """, id));
        out.set("sets_by_year", rows("""
                SELECT date_part('year', coalesce(s.ranked_date, s.submitted_date))::int AS year, count(*) AS sets
                FROM osu_user_beatmapsets ub JOIN beatmapsets s USING (osu_beatmapset_id)
                WHERE ub.osu_user_id = ? AND ub.kind IN ('ranked', 'loved', 'pending', 'graveyard')
                  AND coalesce(s.ranked_date, s.submitted_date) IS NOT NULL
                GROUP BY 1 ORDER BY 1
                """, id));
        out.set("modes", rows("SELECT mode, count(*) AS diffs FROM beatmaps WHERE user_id = ? GROUP BY 1 ORDER BY 2 DESC", id));
        out.set("genres", named(rows("""
                SELECT s.genre_id AS id, count(*) AS sets
                FROM osu_user_beatmapsets ub JOIN beatmapsets s USING (osu_beatmapset_id)
                WHERE ub.osu_user_id = ? AND ub.kind IN ('ranked', 'loved', 'pending', 'graveyard') AND s.genre_id IS NOT NULL
                GROUP BY 1 ORDER BY 2 DESC
                """, id), GENRES));
        out.set("languages", named(rows("""
                SELECT s.language_id AS id, count(*) AS sets
                FROM osu_user_beatmapsets ub JOIN beatmapsets s USING (osu_beatmapset_id)
                WHERE ub.osu_user_id = ? AND ub.kind IN ('ranked', 'loved', 'pending', 'graveyard') AND s.language_id IS NOT NULL
                GROUP BY 1 ORDER BY 2 DESC
                """, id), LANGUAGES));

        out.set("collabs", rows("""
                WITH c AS (
                    SELECT s.user_id AS other_id FROM beatmaps b JOIN beatmapsets s USING (osu_beatmapset_id)
                    WHERE b.user_id = ? AND s.user_id IS DISTINCT FROM ?
                    UNION ALL
                    SELECT b.user_id FROM beatmaps b JOIN beatmapsets s USING (osu_beatmapset_id)
                    WHERE s.user_id = ? AND b.user_id IS DISTINCT FROM ?
                ), top AS (
                    SELECT other_id, count(*) AS diffs FROM c WHERE other_id IS NOT NULL
                    GROUP BY other_id ORDER BY diffs DESC, other_id LIMIT 10
                ), names AS (
                    SELECT user_id AS id, creator AS n FROM beatmapsets
                    WHERE user_id IN (SELECT other_id FROM top) AND creator IS NOT NULL
                    UNION ALL
                    SELECT (o->>'id')::bigint, o->>'username'
                    FROM beatmaps b,
                         jsonb_array_elements(CASE WHEN jsonb_typeof(b.owners) = 'array' THEN b.owners ELSE '[]'::jsonb END) o
                    WHERE b.owners IS NOT NULL AND (o->>'id')::bigint IN (SELECT other_id FROM top)
                ), nm AS (SELECT id, max(n) AS n FROM names GROUP BY id)
                SELECT t.other_id AS osu_user_id, coalesce(u.username, nm.n) AS username,
                       coalesce(u.avatar_url, 'https://a.ppy.sh/' || t.other_id) AS avatar_url,
                       (u.osu_user_id IS NOT NULL) AS in_database, t.diffs
                FROM top t
                LEFT JOIN osu_users u ON u.osu_user_id = t.other_id AND u.username IS NOT NULL
                LEFT JOIN nm ON nm.id = t.other_id
                ORDER BY t.diffs DESC, t.other_id
                """, id, id, id, id));
        return out;
    }

    private JsonNode globalAnalytics() throws Exception {
        ObjectNode out = JSON.createObjectNode();
        out.set("overview", overview());
        out.set("stars_histogram", starsHistogram("TRUE"));
        out.set("sets_by_status", rows("SELECT status, count(*) AS sets FROM beatmapsets GROUP BY 1 ORDER BY 2 DESC"));
        out.set("sets_by_year", rows("""
                SELECT date_part('year', coalesce(ranked_date, submitted_date))::int AS year, count(*) AS sets
                FROM beatmapsets WHERE coalesce(ranked_date, submitted_date) IS NOT NULL GROUP BY 1 ORDER BY 1
                """));
        out.set("modes", rows("SELECT mode, count(*) AS diffs FROM beatmaps GROUP BY 1 ORDER BY 2 DESC"));
        out.set("genres", named(rows("SELECT genre_id AS id, count(*) AS sets FROM beatmapsets WHERE genre_id IS NOT NULL GROUP BY 1 ORDER BY 2 DESC"), GENRES));
        out.set("languages", named(rows("SELECT language_id AS id, count(*) AS sets FROM beatmapsets WHERE language_id IS NOT NULL GROUP BY 1 ORDER BY 2 DESC"), LANGUAGES));
        return out;
    }

    private ArrayNode starsHistogram(String where, Object... params) throws Exception {
        long[] counts = new long[10];
        for (JsonNode h : rows("SELECT LEAST(width_bucket(difficulty_rating, 0, 10, 10), 10) AS bucket, count(*) AS diffs "
                + "FROM beatmaps WHERE difficulty_rating IS NOT NULL AND " + where + " GROUP BY 1", params)) {
            int b = h.get("bucket").asInt();
            if (b >= 1 && b <= 10) counts[b - 1] = h.get("diffs").asLong();
        }
        ArrayNode histogram = JSON.createArrayNode();
        for (int i = 0; i < 10; i++) {
            ObjectNode o = histogram.addObject();
            o.put("stars", i + "-" + (i + 1));
            o.put("from", i);
            o.put("to", i + 1);
            o.put("diffs", counts[i]);
        }
        return histogram;
    }

    private static ArrayNode named(ArrayNode rows, Map<Integer, String> names) {
        for (JsonNode r : rows) ((ObjectNode) r).put("name", names.getOrDefault(r.get("id").asInt(), "Other"));
        return rows;
    }

    private JsonNode mapperBeatmapsets(long id, Map<String, String> q) throws Exception {
        requireMapper(id);
        int limit = intParam(q, "limit", DEFAULT_LIMIT, 1, MAX_LIMIT);
        int offset = intParam(q, "offset", 0, 0, Integer.MAX_VALUE);
        String kind = q.get("kind");
        if (kind != null && !kind.isEmpty() && !kind.equals("all") && !KINDS.contains(kind))
            throw new ApiError(400, "kind: all | " + String.join(" | ", KINDS));

        String sort = q.getOrDefault("sort", "updated");
        String column = switch (sort) {
            case "updated" -> "s.last_updated";
            case "date" -> "coalesce(s.ranked_date, s.submitted_date)";
            case "plays" -> "s.play_count";
            case "favourites" -> "s.favourite_count";
            case "title" -> "lower(s.title)";
            default -> throw new ApiError(400, "sort: updated | date | plays | favourites | title");
        };
        String order = q.getOrDefault("order", sort.equals("title") ? "asc" : "desc").toLowerCase();
        if (!order.equals("asc") && !order.equals("desc")) throw new ApiError(400, "order: asc | desc");

        List<Object> p = new ArrayList<>(List.of(id));
        String where = "ub.osu_user_id = ?";
        if (kind != null && !kind.isEmpty() && !kind.equals("all")) {
            where += " AND ub.kind = ?";
            p.add(kind);
        }
        String sql = """
                SELECT ub.kind, s.osu_beatmapset_id, s.artist, s.title, s.creator, s.status,
                       s.favourite_count, s.play_count, s.cover_url, s.submitted_date, s.ranked_date, s.last_updated,
                       d.diffs, d.max_stars, d.stars, count(*) OVER () AS total_count
                FROM osu_user_beatmapsets ub
                JOIN beatmapsets s USING (osu_beatmapset_id)
                LEFT JOIN LATERAL (SELECT count(*) AS diffs, max(difficulty_rating) AS max_stars,
                                          array_agg(difficulty_rating ORDER BY difficulty_rating) AS stars
                                   FROM beatmaps b WHERE b.osu_beatmapset_id = s.osu_beatmapset_id) d ON true
                WHERE %s
                ORDER BY %s %s NULLS LAST, s.osu_beatmapset_id
                LIMIT ? OFFSET ?
                """.formatted(where, column, order.toUpperCase());
        List<Object> full = new ArrayList<>(p);
        full.add(limit);
        full.add(offset);
        ArrayNode items = rows(sql, full.toArray());
        long total = items.isEmpty()
                ? one("SELECT count(*) AS c FROM osu_user_beatmapsets ub WHERE " + where, p.toArray()).get("c").asLong()
                : items.get(0).get("total_count").asLong();
        items.forEach(i -> ((ObjectNode) i).remove("total_count"));
        return page(total, limit, offset, items);
    }

    private JsonNode mapperActivity(long id) throws Exception {
        requireMapper(id);
        return rows("""
                WITH m AS (
                    SELECT date_trunc('month', s.submitted_date)::date AS month, count(*) AS sets
                    FROM osu_user_beatmapsets ub JOIN beatmapsets s USING (osu_beatmapset_id)
                    WHERE ub.osu_user_id = ? AND ub.kind IN ('ranked', 'loved', 'pending', 'graveyard')
                      AND s.submitted_date IS NOT NULL
                    GROUP BY 1
                )
                SELECT to_char(g.month, 'YYYY-MM-DD') AS month, coalesce(m.sets, 0) AS sets
                FROM (SELECT generate_series(min(month), max(month), interval '1 month')::date AS month FROM m) g
                LEFT JOIN m USING (month)
                ORDER BY g.month
                """, id);
    }

    private JsonNode mapperHistory(long id, Map<String, String> q) throws Exception {
        requireMapper(id);
        int days = intParam(q, "days", 90, 1, 3650);
        return rows("""
                SELECT snapshot_date, pp, global_rank, country_rank, play_count, hit_accuracy,
                       follower_count, mapping_follower_count,
                       ranked_beatmapset_count, loved_beatmapset_count, pending_beatmapset_count,
                       graveyard_beatmapset_count, guest_beatmapset_count, favourite_beatmapset_count
                FROM osu_user_snapshots
                WHERE osu_user_id = ? AND snapshot_date >= current_date - ?
                ORDER BY snapshot_date
                """, id, days);
    }

    private JsonNode beatmapset(long id) throws Exception {
        ArrayNode r = rows("""
                SELECT osu_beatmapset_id, user_id, creator, artist, artist_unicode, title, title_unicode, source, tags,
                       status, genre_id, language_id, bpm, favourite_count, play_count, nsfw, video, storyboard,
                       cover_url, submitted_date, ranked_date, last_updated
                FROM beatmapsets WHERE osu_beatmapset_id = ?
                """, id);
        if (r.isEmpty()) throw new ApiError(404, "Карту не знайдено");
        ObjectNode out = (ObjectNode) r.get(0);
        out.set("beatmaps", rows("""
                SELECT osu_beatmap_id, version, mode, status, difficulty_rating, total_length, hit_length, bpm,
                       cs, ar, accuracy AS od, drain AS hp, count_circles, count_sliders, count_spinners,
                       max_combo, playcount, passcount, user_id, fail_times, owners
                FROM beatmaps WHERE osu_beatmapset_id = ? ORDER BY difficulty_rating
                """, id));
        out.set("history", rows("""
                SELECT snapshot_date, favourite_count, play_count
                FROM beatmapset_snapshots WHERE osu_beatmapset_id = ? ORDER BY snapshot_date
                """, id));
        return out;
    }

    private JsonNode leaderboard(String name, Map<String, String> q) throws Exception {
        int limit = intParam(q, "limit", DEFAULT_LIMIT, 1, MAX_LIMIT);
        switch (name) {
            case "ranked":
                return rows("""
                        SELECT osu_user_id, username, avatar_url, ranked_beatmapset_count
                        FROM osu_users WHERE ranked_beatmapset_count > 0
                        ORDER BY ranked_beatmapset_count DESC, osu_user_id LIMIT ?
                        """, limit);
            case "popular":
                return rows("""
                        SELECT u.osu_user_id, u.username, u.avatar_url, count(*) AS ranked_sets,
                               sum(s.favourite_count) AS favourites, sum(s.play_count) AS plays
                        FROM osu_users u
                        JOIN osu_user_beatmapsets ub USING (osu_user_id)
                        JOIN beatmapsets s USING (osu_beatmapset_id)
                        WHERE ub.kind = 'ranked'
                        GROUP BY u.osu_user_id, u.username, u.avatar_url
                        ORDER BY favourites DESC NULLS LAST, u.osu_user_id LIMIT ?
                        """, limit);
            case "pp":
                return rows("""
                        SELECT u.osu_user_id, u.username, u.avatar_url, s.pp, s.global_rank, s.country_rank, s.snapshot_date
                        FROM osu_users u
                        JOIN LATERAL (SELECT * FROM osu_user_snapshots x WHERE x.osu_user_id = u.osu_user_id
                                      ORDER BY snapshot_date DESC LIMIT 1) s ON true
                        WHERE s.pp IS NOT NULL
                        ORDER BY s.pp DESC, u.osu_user_id LIMIT ?
                        """, limit);
            case "growth": {
                int days = intParam(q, "days", 30, 1, 365);
                return rows("""
                        WITH w AS (
                            SELECT osu_user_id, follower_count,
                                   first_value(follower_count) OVER (PARTITION BY osu_user_id ORDER BY snapshot_date) AS first_value,
                                   row_number() OVER (PARTITION BY osu_user_id ORDER BY snapshot_date DESC) AS rn
                            FROM osu_user_snapshots WHERE snapshot_date >= current_date - ?
                        )
                        SELECT u.osu_user_id, u.username, u.avatar_url, w.first_value AS followers_before,
                               w.follower_count AS followers_now, w.follower_count - w.first_value AS gained
                        FROM w JOIN osu_users u USING (osu_user_id)
                        WHERE w.rn = 1 AND w.follower_count IS NOT NULL AND w.first_value IS NOT NULL
                        ORDER BY gained DESC, u.osu_user_id LIMIT ?
                        """, days, limit);
            }
            case "hardest-maps": {
                String status = q.getOrDefault("status", "ranked_loved");
                String cond = switch (status) {
                    case "ranked_loved" -> "s.status IN ('ranked', 'approved', 'loved')";
                    case "all" -> "TRUE";
                    case "ranked" -> "s.status IN ('ranked', 'approved')";
                    case "loved", "qualified", "pending", "graveyard", "wip" -> "s.status = '" + status + "'";
                    default -> throw new ApiError(400, "status: ranked_loved | ranked | loved | qualified | pending | graveyard | wip | all");
                };
                return rows("""
                        SELECT b.osu_beatmap_id, b.osu_beatmapset_id, b.user_id,
                               coalesce(u.username, CASE WHEN jsonb_typeof(b.owners) = 'array' THEN b.owners->0->>'username' END) AS username,
                               s.artist, s.title, b.version, b.difficulty_rating, b.mode, s.status
                        FROM beatmaps b
                        JOIN beatmapsets s USING (osu_beatmapset_id)
                        LEFT JOIN osu_users u ON u.osu_user_id = b.user_id
                        WHERE b.difficulty_rating IS NOT NULL AND %s
                        ORDER BY b.difficulty_rating DESC, b.osu_beatmap_id LIMIT ?
                        """.formatted(cond), limit);
            }
            case "popular-sets": {
                String sort = q.getOrDefault("sort", "favourites");
                String column = switch (sort) {
                    case "favourites" -> "favourite_count";
                    case "plays" -> "play_count";
                    default -> throw new ApiError(400, "sort: favourites | plays");
                };
                return rows("""
                        SELECT osu_beatmapset_id, artist, title, creator, user_id, cover_url, status, favourite_count, play_count
                        FROM beatmapsets WHERE %s IS NOT NULL
                        ORDER BY %s DESC, osu_beatmapset_id LIMIT ?
                        """.formatted(column, column), limit);
            }
            case "followers":
            case "kudosu":
            case "guest": {
                String column = switch (name) {
                    case "followers" -> "follower_count";
                    case "kudosu" -> "kudosu_total";
                    default -> "guest_diffs";
                };
                return rows(MAPPER_STATS + """
                        SELECT osu_user_id, username, avatar_url, follower_count, kudosu_total, guest_diffs, ranked_sets
                        FROM ms WHERE %s > 0
                        ORDER BY %s DESC, osu_user_id LIMIT ?
                        """.formatted(column, column), limit);
            }
            default:
                throw new ApiError(404, "Невідомий лідерборд. Доступні: ranked, popular, followers, kudosu, guest, hardest-maps, popular-sets, pp, growth");
        }
    }

    private void requireMapper(long id) throws Exception {
        if (rows("SELECT 1 FROM osu_users WHERE osu_user_id = ? AND username IS NOT NULL", id).isEmpty())
            throw new ApiError(404, "Мапера не знайдено (або його профіль ще не завантажено)");
    }

    private ArrayNode rows(String sql, Object... params) throws Exception {
        return (ArrayNode) JSON.readTree(dao.queryJson(sql, List.of(params)));
    }

    private JsonNode one(String sql, Object... params) throws Exception {
        ArrayNode r = rows(sql, params);
        return r.isEmpty() ? JSON.createObjectNode() : r.get(0);
    }

    private static ObjectNode page(long total, int limit, int offset, ArrayNode items) {
        ObjectNode o = JSON.createObjectNode();
        o.put("total", total);
        o.put("limit", limit);
        o.put("offset", offset);
        o.set("items", items);
        return o;
    }

    private static long id(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            throw new ApiError(400, "id має бути числом");
        }
    }

    static int intParam(Map<String, String> q, String name, int def, int min, int max) {
        String v = q.get(name);
        if (v == null || v.isEmpty()) return def;
        long n;
        try {
            n = Long.parseLong(v);
        } catch (NumberFormatException e) {
            throw new ApiError(400, name + " має бути числом");
        }
        if (n < min) throw new ApiError(400, name + " має бути не менше " + min);
        return (int) Math.min(n, max);
    }
}
