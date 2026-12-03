package com.l3water.gis.layer;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.l3water.gis.layer.ValvePlanPort.Plan;
import com.l3water.gis.layer.ValvePlanPort.Summary;

@Component
public class ValvePlanService {

    static final int MAX_NAME = 64;
    static final int MAX_EDGE_ID = 32;
    static final int MAX_SOURCE_NODE_ID = 64;

    static final int MAX_FEATURES_CHARS = 2_000_000;

    static final Set<String> KINDS = Set.of("burst", "valve");

    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final ValvePlanPort store;
    private final ObjectMapper json;
    private final Clock clock;

    @Autowired
    public ValvePlanService(ValvePlanPort store, ObjectMapper objectMapper) {
        this(store, objectMapper, Clock.system(ZONE));
    }

    ValvePlanService(ValvePlanPort store, ObjectMapper objectMapper, Clock clock) {
        this.store = store;
        this.json = objectMapper;
        this.clock = clock;
    }

    public Map<String, Object> list() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Summary s : store.list()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", s.name());
            row.put("kind", s.kind());
            row.put("edgeId", s.edgeId());
            row.put("sourceNodeId", s.sourceNodeId());
            row.put("createdAt", s.createdAt());
            row.put("createdBy", s.createdBy());
            rows.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("plans", rows);
        return data;
    }

    public Map<String, Object> save(Map<String, Object> body, String actor) {
        if (body == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String name = requireText(body.get("name"), "预案名称不能为空");
        if (name.length() > MAX_NAME) {
            throw new IllegalArgumentException(
                    "预案名称过长：限 " + MAX_NAME + " 字，当前 " + name.length() + " 字");
        }

        if (name.indexOf('/') >= 0) {
            throw new IllegalArgumentException("预案名称不能包含 /：读取按名字走路径");
        }
        String kind = text(body.get("kind"));
        if (!KINDS.contains(kind)) {
            throw new IllegalArgumentException("预案类型不对：只认 burst / valve");
        }
        String edgeId = optionalText(body.get("edgeId"), "爆管管段编号", MAX_EDGE_ID);
        String sourceNodeId = optionalText(body.get("sourceNodeId"), "水源侧端点编号", MAX_SOURCE_NODE_ID);

        Object raw = body.get("features");
        if (!(raw instanceof Map)) {
            throw new IllegalArgumentException("预案内容不对：features 必须是 JSON 对象");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> features = (Map<String, Object>) raw;
        int size = serializedLength(features);
        if (size > MAX_FEATURES_CHARS) {
            throw new IllegalArgumentException(
                    "预案内容过大：限 " + MAX_FEATURES_CHARS + " 字符，当前 " + size + " 字符");
        }

        String createdAt = LocalDateTime.now(clock).format(DISPLAY);
        if (!store.insert(new Plan(name, kind, edgeId, sourceNodeId, createdAt, blankToNull(actor), features))) {
            throw new IllegalArgumentException("预案名称已存在：" + name);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("name", name);
        data.put("createdAt", createdAt);
        return data;
    }

    public Map<String, Object> read(String name) {
        Plan p = store.findByName(name);
        if (p == null) {
            throw new IllegalArgumentException("预案不存在：" + name);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("name", p.name());
        data.put("kind", p.kind());
        data.put("edgeId", p.edgeId());
        data.put("sourceNodeId", p.sourceNodeId());
        data.put("createdAt", p.createdAt());
        data.put("createdBy", p.createdBy());
        data.put("features", p.features());
        return data;
    }

    public Map<String, Object> delete(String name) {
        if (!store.delete(name)) {
            throw new IllegalArgumentException("预案不存在：" + name);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("name", name);
        data.put("deleted", 1);
        return data;
    }

    private int serializedLength(Map<String, Object> features) {
        try {
            return json.writeValueAsString(features).length();
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("预案内容无法序列化：请只放 JSON 可表达的值");
        }
    }

    private static String requireText(Object v, String message) {
        String s = text(v);
        if (s.isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return s;
    }

    private static String optionalText(Object v, String label, int max) {
        String s = text(v);
        if (s.isEmpty()) {
            return null;
        }
        if (s.length() > max) {
            throw new IllegalArgumentException(label + "过长：限 " + max + " 字，当前 " + s.length() + " 字");
        }
        return s;
    }

    private static String text(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
