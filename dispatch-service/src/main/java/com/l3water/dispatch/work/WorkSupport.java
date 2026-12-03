package com.l3water.dispatch.work;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class WorkSupport {

    private final WorkQueryPort db;
    private final ObjectMapper json = new ObjectMapper();

    public WorkSupport(WorkQueryPort db) {
        this.db = db;
    }

    public Map<String, Object> form(WorkDomain d, Map<String, String> params) {
        Set<String> allowed = db.columns(d);
        Map<String, String> compact = null;
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : params.entrySet()) {
            String v = e.getValue();
            if (v == null || v.isEmpty()) {
                continue;
            }
            String spaced = normalize(e.getKey());
            String joined = spaced.replace("_", "");
            String hit = allowed.contains(spaced) ? spaced : (allowed.contains(joined) ? joined : null);
            if (hit == null) {

                if (compact == null) {
                    compact = compactColumns(allowed);
                }
                hit = compact.get(joined);
            }
            if (hit == null) {
                continue;
            }
            out.put(hit, v);
        }
        return out;
    }

    private static Map<String, String> compactColumns(Set<String> allowed) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String c : allowed) {
            m.putIfAbsent(c.replace("_", ""), c);
        }
        return m;
    }

    static String normalize(String name) {
        StringBuilder b = new StringBuilder();
        for (char c : name.toCharArray()) {
            if (Character.isUpperCase(c)) {
                b.append('_').append(Character.toLowerCase(c));
            } else {
                b.append(c);
            }
        }
        String s = b.toString();

        while (s.contains("__")) {
            s = s.replace("__", "_");
        }
        return s.startsWith("_") ? s.substring(1) : s;
    }

    public String ok(WorkTaskService.R r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("result", "success");
        if (r != null && r.message != null) {
            m.put("message", r.message);
        }
        if (r != null && r.nextTaskId != null && !r.nextTaskId.isBlank() && !"null".equals(r.nextTaskId)) {
            m.put("nextTaskId", r.nextTaskId);
        }
        return write(m);
    }

    public String fail(String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("result", "fail");
        if (message != null && !message.isEmpty()) {
            m.put("message", message);
        }
        return write(m);
    }

    public String of(WorkTaskService.R r) {
        return r.ok ? ok(r) : fail(r.message);
    }

    private String write(Map<String, Object> m) {
        try {
            return json.writeValueAsString(m);
        } catch (Exception e) {
            return "{\"result\":\"fail\",\"message\":\"响应序列化失败\"}";
        }
    }
}
