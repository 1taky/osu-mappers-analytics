package ua.osusync;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.OffsetDateTime;

final class J {
    private J() {}

    private static JsonNode at(JsonNode n, String... path) {
        JsonNode cur = n;
        for (String p : path) {
            if (cur == null || cur.isMissingNode() || cur.isNull()) return null;
            cur = cur.get(p);
        }
        return (cur == null || cur.isMissingNode() || cur.isNull()) ? null : cur;
    }

    static boolean has(JsonNode n, String... path) { return at(n, path) != null; }

    static String text(JsonNode n, String... path) {
        JsonNode v = at(n, path);
        return v == null ? null : v.asText();
    }

    static Integer integer(JsonNode n, String... path) {
        JsonNode v = at(n, path);
        return (v == null || !v.canConvertToInt()) ? null : v.asInt();
    }

    static Long longv(JsonNode n, String... path) {
        JsonNode v = at(n, path);
        return (v == null || !v.canConvertToLong()) ? null : v.asLong();
    }

    static Double dbl(JsonNode n, String... path) {
        JsonNode v = at(n, path);
        return (v == null || !v.isNumber()) ? null : v.asDouble();
    }

    static Boolean bool(JsonNode n, String... path) {
        JsonNode v = at(n, path);
        return v == null ? null : v.asBoolean();
    }

    static OffsetDateTime ts(JsonNode n, String... path) {
        String s = text(n, path);
        if (s == null || s.isBlank()) return null;
        try { return OffsetDateTime.parse(s); } catch (Exception e) { return null; }
    }

    static LocalDate date(JsonNode n, String... path) {
        JsonNode v = at(n, path);
        if (v == null) return null;
        try {
            if (v.isArray()) {
                if (v.size() == 3) return LocalDate.of(v.get(0).asInt(), v.get(1).asInt(), v.get(2).asInt());
                if (v.size() == 2) return LocalDate.ofYearDay(v.get(0).asInt(), v.get(1).asInt());
                return null;
            }
            String s = v.asText();
            return s.length() < 10 ? null : LocalDate.parse(s.substring(0, 10));
        } catch (Exception e) {
            return null;
        }
    }

    static JsonNode node(JsonNode n, String... path) { return at(n, path); }
}
