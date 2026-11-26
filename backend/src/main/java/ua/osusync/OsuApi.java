package ua.osusync;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class OsuApi {
    public static final int PAGE_LIMIT = 100;
    private static final int MAX_ATTEMPTS = 5;

    public static final class AuthException extends RuntimeException {
        private static final long serialVersionUID = 1L;
        public AuthException(String m) { super(m); }
    }

    private final String clientId, clientSecret, apiBase, tokenUrl;
    private final long minIntervalMs;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private final ObjectMapper om = new ObjectMapper();

    private String token;
    private Instant tokenExpiresAt = Instant.EPOCH;
    private long lastRequestAt = 0;

    public OsuApi(String clientId, String clientSecret) {
        this(clientId, clientSecret, "https://osu.ppy.sh/api/v2", "https://osu.ppy.sh/oauth/token", 1200);
    }

    OsuApi(String clientId, String clientSecret, String apiBase, String tokenUrl, long minIntervalMs) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.apiBase = apiBase;
        this.tokenUrl = tokenUrl;
        this.minIntervalMs = minIntervalMs;
    }

    public JsonNode getUser(long userId) throws InterruptedException {
        return get("/users/" + userId);
    }

    public List<JsonNode> getUserBeatmapsets(long userId, String kind, int offset) throws InterruptedException {
        return toList(get("/users/" + userId + "/beatmapsets/" + kind + "?limit=" + PAGE_LIMIT + "&offset=" + offset));
    }

    public List<JsonNode> getBeatmaps(List<Long> ids) throws InterruptedException {
        if (ids.isEmpty() || ids.size() > 50) throw new IllegalArgumentException("потрібно 1..50 ID");
        StringBuilder q = new StringBuilder("/beatmaps?");
        for (int i = 0; i < ids.size(); i++) q.append(i > 0 ? "&" : "").append("ids%5B%5D=").append(ids.get(i));
        JsonNode root = get(q.toString());
        return root == null ? List.of() : toList(root.get("beatmaps"));
    }

    private static List<JsonNode> toList(JsonNode arr) {
        List<JsonNode> out = new ArrayList<>();
        if (arr != null && arr.isArray()) arr.forEach(out::add);
        return out;
    }

    private JsonNode get(String pathAndQuery) throws InterruptedException {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            ensureToken();
            throttle();
            HttpRequest req = HttpRequest.newBuilder(URI.create(apiBase + pathAndQuery))
                    .timeout(Duration.ofSeconds(30))
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer " + token)
                    .GET().build();
            HttpResponse<String> resp;
            try {
                resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            } catch (IOException e) {
                pause("мережева помилка " + e, attempt * 2000L);
                continue;
            }
            int code = resp.statusCode();
            if (code == 200) {
                try { return om.readTree(resp.body()); }
                catch (IOException e) { throw new RuntimeException("Некоректний JSON від " + pathAndQuery, e); }
            }
            if (code == 404) return null;
            if (code == 401) { token = null; continue; }
            if (code == 429) {
                long sec = resp.headers().firstValue("Retry-After").map(s -> Long.parseLong(s.trim())).orElse(60L);
                pause("429 Too Many Requests", sec * 1000);
                continue;
            }
            if (code >= 500) { pause("HTTP " + code, attempt * 2000L); continue; }
            throw new RuntimeException("HTTP " + code + " для " + pathAndQuery);
        }
        throw new RuntimeException("Не вдалося виконати запит після " + MAX_ATTEMPTS + " спроб: " + pathAndQuery);
    }

    private void throttle() throws InterruptedException {
        long wait = lastRequestAt + minIntervalMs - System.currentTimeMillis();
        if (wait > 0) Thread.sleep(wait);
        lastRequestAt = System.currentTimeMillis();
    }

    private void ensureToken() {
        if (token != null && Instant.now().isBefore(tokenExpiresAt.minusSeconds(60))) return;
        try {
            String body = om.writeValueAsString(Map.of(
                    "client_id", Integer.parseInt(clientId), "client_secret", clientSecret,
                    "grant_type", "client_credentials", "scope", "public"));
            HttpResponse<String> resp = http.send(
                    HttpRequest.newBuilder(URI.create(tokenUrl))
                            .header("Content-Type", "application/json").header("Accept", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) throw new AuthException("Токен не отримано: HTTP " + resp.statusCode());
            JsonNode j = om.readTree(resp.body());
            token = j.get("access_token").asText();
            tokenExpiresAt = Instant.now().plusSeconds(j.path("expires_in").asLong(3600));
        } catch (IOException | InterruptedException e) {
            throw new AuthException("Помилка при отриманні токена: " + e);
        }
    }

    private static void pause(String why, long ms) throws InterruptedException {
        log(why + ", чекаю " + ms / 1000 + " с і повторюю");
        Thread.sleep(ms);
    }

    static void log(String m) { System.out.println(Instant.now() + " " + m); }
}
