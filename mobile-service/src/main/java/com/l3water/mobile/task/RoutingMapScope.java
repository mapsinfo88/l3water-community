package com.l3water.mobile.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

public final class RoutingMapScope {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private RoutingMapScope() {
    }

    public record Marked(String json, int index, int signed, int total) {
    }

    public static int total(String raw) {
        JsonNode polyline = polyline(raw);
        return polyline == null ? 0 : polyline.size();
    }

    public static int signed(String raw) {
        JsonNode polyline = polyline(raw);
        if (polyline == null) {
            return 0;
        }
        int n = 0;
        for (JsonNode p : polyline) {
            if (isSigned(p)) {
                n++;
            }
        }
        return n;
    }

    public static Marked markNext(String raw, String timeText) {
        JsonNode root = root(raw);
        if (root == null) {
            return null;
        }
        JsonNode polyline = root.get("polyline");
        if (polyline == null || !polyline.isArray() || polyline.size() == 0) {
            return null;
        }
        ObjectNode next = null;
        int index = 0;
        int signed = 0;
        for (int i = 0; i < polyline.size(); i++) {
            JsonNode p = polyline.get(i);
            if (isSigned(p)) {
                signed++;
                continue;
            }
            if (next == null && p instanceof ObjectNode o) {
                next = o;
                index = i + 1;
            }
        }
        if (next == null) {
            return null;
        }
        next.put("hasSignIn", 1);
        next.put("signInTime", timeText);
        signed++;

        return new Marked(root.toString(), index, signed, polyline.size());
    }

    private static boolean isSigned(JsonNode point) {
        JsonNode v = point.get("hasSignIn");
        if (v == null || v.isNull()) {
            return false;
        }

        String s = v.asText("0").trim();
        return "1".equals(s) || "true".equalsIgnoreCase(s);
    }

    private static JsonNode polyline(String raw) {
        JsonNode root = root(raw);
        JsonNode polyline = root == null ? null : root.get("polyline");
        return polyline != null && polyline.isArray() ? polyline : null;
    }

    private static JsonNode root(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readTree(raw);
        } catch (Exception e) {
            return null;
        }
    }
}
