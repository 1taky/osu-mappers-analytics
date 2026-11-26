package ua.osusync;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Mappers {
    private Mappers() {}

    record Jsonb(String json) {}

    static final List<String> COUNT_FIELDS = List.of(
            "beatmap_playcounts_count", "favourite_beatmapset_count", "follower_count",
            "graveyard_beatmapset_count", "guest_beatmapset_count", "loved_beatmapset_count",
            "mapping_follower_count", "pending_beatmapset_count", "ranked_beatmapset_count");

    static Map<String, Object> user(long id, JsonNode u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("osu_user_id", id);
        m.put("username", J.text(u, "username"));
        m.put("country_code", J.text(u, "country_code") != null ? J.text(u, "country_code") : J.text(u, "country", "code"));
        m.put("avatar_url", J.text(u, "avatar_url"));
        m.put("join_date", J.ts(u, "join_date"));
        m.put("last_visit", J.ts(u, "last_visit"));
        m.put("is_active", J.bool(u, "is_active"));
        m.put("is_bot", J.bool(u, "is_bot"));
        m.put("is_supporter", J.bool(u, "is_supporter"));
        m.put("playmode", J.text(u, "playmode"));
        m.put("location", J.text(u, "location"));
        m.put("interests", J.text(u, "interests"));
        m.put("discord", J.text(u, "discord"));
        m.put("twitter", J.text(u, "twitter"));
        m.put("website", J.text(u, "website"));
        m.put("post_count", J.integer(u, "post_count"));
        m.put("kudosu_total", J.integer(u, "kudosu", "total"));
        m.put("page", J.text(u, "page", "raw"));
        for (String c : COUNT_FIELDS) m.put(c, J.integer(u, c));
        m.put("groups", json(u, "groups"));
        m.put("account_history", json(u, "account_history"));
        m.put("monthly_playcounts", json(u, "monthly_playcounts"));
        OffsetDateTime now = OffsetDateTime.now();
        m.put("fetched_at", now);
        m.put("profile_synced_at", now);
        m.put("raw", new Jsonb(u.toString()));
        return m;
    }

    static Map<String, Object> userSnapshot(long id, JsonNode u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("osu_user_id", id);
        m.put("taken_at", OffsetDateTime.now());
        for (String c : COUNT_FIELDS) m.put(c, J.integer(u, c));
        m.put("pp", J.dbl(u, "statistics", "pp"));
        m.put("global_rank", J.integer(u, "statistics", "global_rank"));
        m.put("country_rank", J.integer(u, "statistics", "country_rank"));
        m.put("play_count", J.integer(u, "statistics", "play_count"));
        m.put("hit_accuracy", J.dbl(u, "statistics", "hit_accuracy"));
        return m;
    }

    static Map<String, Object> setSnapshot(JsonNode s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("osu_beatmapset_id", J.longv(s, "id"));
        m.put("taken_at", OffsetDateTime.now());
        m.put("favourite_count", J.integer(s, "favourite_count"));
        m.put("play_count", J.longv(s, "play_count"));
        return m;
    }

    static Map<String, Object> beatmapset(JsonNode s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("osu_beatmapset_id", J.longv(s, "id"));
        m.put("user_id", J.longv(s, "user_id"));
        m.put("creator", J.text(s, "creator"));
        m.put("artist", J.text(s, "artist"));
        m.put("artist_unicode", J.text(s, "artist_unicode"));
        m.put("title", J.text(s, "title"));
        m.put("title_unicode", J.text(s, "title_unicode"));
        m.put("source", J.text(s, "source"));
        m.put("tags", J.text(s, "tags"));
        m.put("status", J.text(s, "status"));
        m.put("genre_id", J.integer(s, "genre_id") != null ? J.integer(s, "genre_id") : J.integer(s, "genre", "id"));
        m.put("language_id", J.integer(s, "language_id") != null ? J.integer(s, "language_id") : J.integer(s, "language", "id"));
        m.put("bpm", J.dbl(s, "bpm"));
        m.put("favourite_count", J.integer(s, "favourite_count"));
        m.put("play_count", J.longv(s, "play_count"));
        m.put("nsfw", J.bool(s, "nsfw"));
        m.put("video", J.bool(s, "video"));
        m.put("storyboard", J.bool(s, "storyboard"));
        m.put("cover_url", J.text(s, "covers", "cover"));
        m.put("submitted_date", J.ts(s, "submitted_date"));
        m.put("ranked_date", J.ts(s, "ranked_date"));
        OffsetDateTime lu = J.ts(s, "last_updated");
        m.put("last_updated", lu != null ? lu : OffsetDateTime.now());
        ObjectNode raw = s.deepCopy();
        raw.remove("beatmaps");
        raw.remove("converts");
        m.put("raw", new Jsonb(raw.toString()));
        return m;
    }

    static Map<String, Object> beatmap(JsonNode b, Long fallbackSetId, boolean detailed) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("osu_beatmap_id", J.longv(b, "id"));
        m.put("osu_beatmapset_id", J.longv(b, "beatmapset_id") != null ? J.longv(b, "beatmapset_id") : fallbackSetId);
        m.put("user_id", J.longv(b, "user_id"));
        m.put("version", J.text(b, "version"));
        m.put("mode", J.text(b, "mode"));
        m.put("status", J.text(b, "status"));
        m.put("difficulty_rating", J.dbl(b, "difficulty_rating"));
        m.put("total_length", J.integer(b, "total_length"));
        m.put("hit_length", J.integer(b, "hit_length"));
        m.put("bpm", J.dbl(b, "bpm"));
        m.put("cs", J.dbl(b, "cs"));
        m.put("ar", J.dbl(b, "ar"));
        m.put("accuracy", J.dbl(b, "accuracy"));
        m.put("drain", J.dbl(b, "drain"));
        m.put("count_circles", J.integer(b, "count_circles"));
        m.put("count_sliders", J.integer(b, "count_sliders"));
        m.put("count_spinners", J.integer(b, "count_spinners"));
        m.put("playcount", J.integer(b, "playcount"));
        m.put("passcount", J.integer(b, "passcount"));
        m.put("checksum", J.text(b, "checksum"));
        m.put("last_updated", J.ts(b, "last_updated"));
        if (detailed) {
            m.put("max_combo", J.integer(b, "max_combo"));
            m.put("fail_times", json(b, "failtimes"));
            m.put("owners", json(b, "owners"));
            m.put("details_fetched_at", OffsetDateTime.now());
        }
        return m;
    }

    private static Jsonb json(JsonNode n, String field) {
        JsonNode v = J.node(n, field);
        return v == null ? null : new Jsonb(v.toString());
    }
}
