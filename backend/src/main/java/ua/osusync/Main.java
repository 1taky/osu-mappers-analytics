package ua.osusync;

import ua.osusync.api.ApiServer;
import ua.osusync.api.JdbcDao;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class Main {
    public static void main(String[] args) throws Exception {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8));

        String phase = "all";
        Integer limit = null;
        int port = Integer.parseInt(env("PORT", "8080"));
        for (String a : args) {
            if (a.startsWith("--limit=")) limit = Integer.valueOf(a.substring(8));
            else if (a.startsWith("--port=")) port = Integer.parseInt(a.substring(7));
            else phase = a;
        }
        if (!List.of("users", "beatmapsets", "beatmaps", "all", "refresh", "serve").contains(phase)) {
            System.out.println("Використання: java -jar osu-sync.jar [users|beatmapsets|beatmaps|all|refresh|serve] [--limit=N] [--port=8080]");
            System.exit(2);
        }

        if (phase.equals("serve")) {
            new ApiServer(new JdbcDao(env("DB_URL", "jdbc:postgresql://localhost:5432/uamappers"),
                    env("DB_USER", "postgres"), env("DB_PASSWORD", "")), port).start();
            return;
        }

        String clientId = env("OSU_CLIENT_ID", null);
        if (!clientId.matches("\\d+")) throw new IllegalArgumentException("OSU_CLIENT_ID має бути числом");
        OsuApi api = new OsuApi(clientId, env("OSU_CLIENT_SECRET", null));

        try (Db db = new Db(env("DB_URL", "jdbc:postgresql://localhost:5432/uamappers"),
                env("DB_USER", "postgres"), env("DB_PASSWORD", ""))) {
            try {
                db.migrate();
            } catch (IllegalStateException e) {
                System.err.println("ПОМИЛКА: " + e.getMessage());
                System.exit(1);
            }
            Sync sync = new Sync(api, db);
            boolean full = phase.equals("all") || phase.equals("refresh");
            try {
                if (phase.equals("refresh")) {
                    System.out.println("[refresh] маперів до оновлення: " + db.startRefresh());
                }
                if (phase.equals("users") || full) sync.users(limit);
                if (phase.equals("beatmapsets") || full) sync.beatmapsets(limit);
                if (phase.equals("beatmaps") || full) sync.beatmaps(limit);
            } catch (OsuApi.AuthException e) {
                System.err.println("ПОМИЛКА АВТОРИЗАЦІЇ: " + e.getMessage() + " (перевірте OSU_CLIENT_ID / OSU_CLIENT_SECRET)");
                System.exit(1);
            }
        }
    }

    private static String env(String name, String def) {
        String v = System.getenv(name);
        if (v != null && !v.isBlank()) return v;
        if (def == null) throw new IllegalArgumentException("Не задано змінну середовища " + name);
        return def;
    }
}
