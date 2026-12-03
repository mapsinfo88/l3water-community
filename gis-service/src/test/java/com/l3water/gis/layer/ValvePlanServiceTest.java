package com.l3water.gis.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.l3water.gis.layer.ValvePlanPort.Plan;
import com.l3water.gis.layer.ValvePlanPort.Summary;

class ValvePlanServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    static class StubPlanPort implements ValvePlanPort {

        final Map<String, Plan> rows = new LinkedHashMap<>();
        final List<Plan> inserted = new ArrayList<>();

        @Override
        public List<Summary> list() {
            List<Summary> out = new ArrayList<>();
            for (Plan p : rows.values()) {
                out.add(new Summary(p.name(), p.kind(), p.edgeId(), p.sourceNodeId(),
                        p.createdAt(), p.createdBy()));
            }
            return out;
        }

        @Override
        public Plan findByName(String name) {
            return rows.get(name);
        }

        @Override
        public boolean insert(Plan plan) {
            inserted.add(plan);
            if (rows.containsKey(plan.name())) {
                return false;
            }
            rows.put(plan.name(), plan);
            return true;
        }

        @Override
        public boolean delete(String name) {
            return rows.remove(name) != null;
        }
    }

    private static ValvePlanService service(StubPlanPort port) {
        return new ValvePlanService(port, new ObjectMapper(),
                Clock.fixed(Instant.parse("2026-11-12T01:41:07Z"), ZONE));
    }

    private static Map<String, Object> body(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }

    private static String rejected(ValvePlanService s, Map<String, Object> body) {
        return assertThrows(IllegalArgumentException.class, () -> s.save(body, "admin")).getMessage();
    }

    @Test
    void saveWritesServerClockAndIdentityAndTrimsName() {
        StubPlanPort port = new StubPlanPort();
        Map<String, Object> data = service(port).save(body(
                "name", "  爆管预案-13599  ",
                "kind", "burst",
                "edgeId", "13599",
                "sourceNodeId", "  ",
                "features", body("isolatable", true),

                "createdAt", "1999-01-01 00:00:00",
                "createdBy", "root"), "admin");

        assertEquals("爆管预案-13599", data.get("name"));
        assertEquals("2026-11-12 09:41:07", data.get("createdAt"));

        Plan stored = port.inserted.get(0);
        assertEquals("2026-11-12 09:41:07", stored.createdAt());
        assertEquals("admin", stored.createdBy());

        assertNull(stored.sourceNodeId());
        assertEquals("13599", stored.edgeId());
        assertEquals(Map.of("isolatable", true), stored.features());
    }

    @Test
    void duplicateNameNeverBecomesASilentSuccess() {
        StubPlanPort port = new StubPlanPort();
        ValvePlanService s = service(port);
        Map<String, Object> b = body("name", "同一个名字", "kind", "valve", "features", body());
        s.save(b, "admin");
        assertTrue(rejected(s, b).contains("预案名称已存在"));
        assertEquals(1, port.rows.size());
    }

    @Test
    void rejectsBadInputBeforeTouchingTheStore() {
        StubPlanPort port = new StubPlanPort();
        ValvePlanService s = service(port);
        Map<String, Object> ok = body("name", "x", "kind", "burst", "features", body());

        assertTrue(rejected(s, body("name", "   ", "kind", "burst", "features", body()))
                .contains("预案名称不能为空"));
        assertTrue(rejected(s, body("name", "a/b", "kind", "burst", "features", body()))
                .contains("预案名称不能包含 /"));
        assertTrue(rejected(s, body("name", "名".repeat(65), "kind", "burst", "features", body()))
                .contains("预案名称过长：限 64 字，当前 65 字"));
        assertTrue(rejected(s, body("name", "x", "kind", "guanbi", "features", body()))
                .contains("预案类型不对：只认 burst / valve"));
        assertTrue(rejected(s, body("name", "x", "kind", "burst"))
                .contains("features 必须是 JSON 对象"));
        assertTrue(rejected(s, body("name", "x", "kind", "burst", "features", List.of(1, 2)))
                .contains("features 必须是 JSON 对象"));
        assertTrue(rejected(s, withAll(ok, "edgeId", "1".repeat(33)))
                .contains("爆管管段编号过长：限 32 字，当前 33 字"));
        assertTrue(rejected(s, withAll(ok, "sourceNodeId", "N".repeat(65)))
                .contains("水源侧端点编号过长：限 64 字，当前 65 字"));
        assertEquals(0, port.inserted.size(), "校验必须在进存储之前");
    }

    @Test
    void oversizedFeaturesAreRejectedWithBothNumbers() {
        StubPlanPort port = new StubPlanPort();

        String huge = "x".repeat(ValvePlanService.MAX_FEATURES_CHARS + 100_000);
        String msg = rejected(service(port),
                body("name", "超大", "kind", "burst", "features", body("blob", huge)));
        assertTrue(msg.contains("预案内容过大"), msg);
        assertTrue(msg.contains("限 2000000 字符"), msg);

        assertTrue(msg.contains("当前 " + (huge.length() + 11) + " 字符"), msg);
        assertEquals(0, port.inserted.size());
    }

    @Test
    void readAndDeleteOfUnknownNameSaySoInsteadOfNpe() {
        ValvePlanService s = service(new StubPlanPort());

        assertTrue(assertThrows(IllegalArgumentException.class, () -> s.read("没存过"))
                .getMessage().contains("预案不存在"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> s.delete("没存过"))
                .getMessage().contains("预案不存在"));
    }

    @Test
    void listProjectsSummaryColumnsOnly() {
        StubPlanPort port = new StubPlanPort();
        ValvePlanService s = service(port);
        s.save(body("name", "甲", "kind", "burst", "features", body("edgeId", "1")), "admin");
        s.save(body("name", "乙", "kind", "valve", "features", body("edgeId", "2")), null);

        List<?> plans = (List<?>) s.list().get("plans");
        assertEquals(List.of("甲", "乙"),
                plans.stream().map(r -> ((Map<?, ?>) r).get("name")).toList());
        Map<?, ?> first = (Map<?, ?>) plans.get(0);
        assertEquals(List.of("name", "kind", "edgeId", "sourceNodeId", "createdAt", "createdBy"),
                List.copyOf(first.keySet()), "列表行不能带 features：一条几十 KB");

        assertEquals("admin", first.get("createdBy"));

        Map<?, ?> second = (Map<?, ?>) plans.get(1);
        assertNull(second.get("createdBy"));
    }

    private static Map<String, Object> withAll(Map<String, Object> base, String key, Object value) {
        Map<String, Object> m = new LinkedHashMap<>(base);
        m.put(key, value);
        return m;
    }
}
