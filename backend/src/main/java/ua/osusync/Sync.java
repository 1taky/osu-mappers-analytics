package ua.osusync;

import com.fasterxml.jackson.databind.JsonNode;
import ua.osusync.Db.UserCounts;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class Sync {
    static final List<String> KINDS = List.of("ranked", "loved", "pending", "graveyard", "guest");

    private final OsuApi api;
    private final Db db;

    public Sync(OsuApi api, Db db) {
        this.api = api;
        this.db = db;
    }

    public void users(Integer limit) throws SQLException, InterruptedException {
        List<Long> ids = db.usersToLoad(limit);
        log("[профілі] залишилось завантажити: " + ids.size());
        int done = 0, failed = 0;
        for (long id : ids) {
            try {
                JsonNode u = api.getUser(id);
                if (u == null) { log("[профілі] " + id + ": 404 (акаунт недоступний), пропускаю"); failed++; }
                else { db.saveUser(id, u); done++; }
            } catch (SQLException | RuntimeException e) {
                if (e instanceof OsuApi.AuthException) throw e;
                failed++;
                log("[профілі] " + id + ": помилка, пропускаю: " + e.getMessage());
            }
            progress("профілі", done + failed, ids.size(), done, failed);
        }
    }

    public void beatmapsets(Integer limit) throws SQLException, InterruptedException {
        List<UserCounts> users = db.usersWithoutMaps(limit);
        log("[карти] маперів залишилось: " + users.size());
        int done = 0, failed = 0;
        for (UserCounts u : users) {
            try {
                for (String kind : KINDS) {
                    walkPages(
                            offset -> api.getUserBeatmapsets(u.userId(), kind, offset),
                            page -> db.saveSets(u.userId(), kind, page),
                            u.counts().get(kind), OsuApi.PAGE_LIMIT);
                }
                db.markMapsSynced(u.userId());
                done++;
            } catch (SQLException | RuntimeException e) {
                if (e instanceof OsuApi.AuthException) throw e;
                failed++;
                log("[карти] мапер " + u.userId() + ": помилка, повторимо наступним запуском: " + e.getMessage());
            }
            progress("карти", done + failed, users.size(), done, failed);
        }
    }

    interface PageFetcher { List<JsonNode> fetch(int offset) throws SQLException, InterruptedException; }
    interface PageSaver { List<Long> save(List<JsonNode> page) throws SQLException; }

    static Set<Long> walkPages(PageFetcher fetcher, PageSaver saver, Integer expected, int pageLimit)
            throws SQLException, InterruptedException {
        Set<Long> seen = new LinkedHashSet<>();
        if (expected != null && expected == 0) return seen;
        int offset = 0;
        while (true) {
            List<JsonNode> page = fetcher.fetch(offset);
            if (page.isEmpty()) break;
            seen.addAll(saver.save(page));
            offset += page.size();
            if (expected != null && seen.size() >= expected) break;
            if (expected == null && page.size() < pageLimit) break;
        }
        return seen;
    }

    public void beatmaps(Integer limit) throws SQLException, InterruptedException {
        List<Long> ids = db.beatmapsToLoad(limit);
        log("[складності] залишилось завантажити: " + ids.size());
        int done = 0, missing = 0, failed = 0;
        for (int from = 0; from < ids.size(); from += 50) {
            List<Long> chunk = new ArrayList<>(ids.subList(from, Math.min(ids.size(), from + 50)));
            try {
                Set<Long> returned = new LinkedHashSet<>();
                for (JsonNode b : api.getBeatmaps(chunk)) {
                    Long id = J.longv(b, "id");
                    if (id == null || !chunk.contains(id)) continue;
                    db.saveBeatmapDetails(id, b);
                    returned.add(id);
                    done++;
                }
                for (long id : chunk) {
                    if (!returned.contains(id)) { db.markBeatmapMissing(id); missing++; }
                }
            } catch (SQLException | RuntimeException e) {
                if (e instanceof OsuApi.AuthException) throw e;
                failed += chunk.size();
                log("[складності] пакет пропущено, повторимо наступним запуском: " + e.getMessage());
            }
            progress("складності", Math.min(ids.size(), from + 50), ids.size(), done, failed);
        }
        if (missing > 0) log("[складності] не знайдено в API (видалені): " + missing);
    }

    private static void progress(String phase, int processed, int total, int ok, int failed) {
        if (processed % 25 == 0 || processed == total) {
            log("[" + phase + "] " + processed + "/" + total + " (ok=" + ok + ", помилок=" + failed + ")");
        }
    }

    private static void log(String m) { OsuApi.log(m); }
}
