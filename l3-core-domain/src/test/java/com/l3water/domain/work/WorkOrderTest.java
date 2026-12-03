package com.l3water.domain.work;

import com.l3water.domain.geo.GeoPoint;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkOrderTest {

    private static WorkOrder order(Map<String, String> formValues) {
        return new WorkOrder(
                "T001", "CL202611240001", TaskType.LEAK, TaskState.ACCEPTED,
                "某路 12 号", new GeoPoint(120.1, 30.2), "测漏", "1",
                Instant.parse("2026-11-24T01:00:00Z"),
                Instant.parse("2026-11-24T09:00:00Z"),
                Boolean.FALSE,
                Instant.parse("2026-11-24T08:00:00Z"),
                null, "U001", "张三", "U002", "李四",
                "E001", null, null, formValues);
    }

    @Test
    void 空回填字段归一为空Map且不可变() {
        WorkOrder w = order(null);
        assertTrue(w.formValues().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> w.formValues().put("k", "v"));
    }

    @Test
    void 回填字段保留插入顺序() {
        Map<String, String> in = new LinkedHashMap<>();
        in.put("pipeDiameter", "1");
        in.put("pipeMateial", "3");
        WorkOrder w = order(in);
        assertEquals("1", w.formValues().get("pipeDiameter"));
        assertEquals("[pipeDiameter, pipeMateial]", w.formValues().keySet().toString());
    }

    @Test
    void 未办结且过时限算超时() {
        WorkOrder w = order(null);
        assertTrue(w.isOverdue(Instant.parse("2026-11-24T10:00:00Z")));
    }

    @Test
    void 办结后不算超时() {
        WorkOrder done = new WorkOrder(
                "T002", "CL2", TaskType.REPAIR, TaskState.FINISHED, null, null, null, null,
                null, Instant.parse("2026-11-24T09:00:00Z"), null, null,
                Instant.parse("2026-11-24T12:00:00Z"), null, null, null, null, null, null, null, null);
        assertFalse(done.isOverdue(Instant.parse("2026-11-25T00:00:00Z")));
    }

    @Test
    void 无时限不算超时() {
        WorkOrder noLimit = new WorkOrder(
                "T003", "CL3", TaskType.EQUIP, TaskState.NOT_STARTED, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null);
        assertFalse(noLimit.isOverdue(Instant.parse("2030-01-01T00:00:00Z")));
    }

    @Test
    void 批次号决定待上送() {
        WorkOrder queued = new WorkOrder(
                "T004", "CL4", TaskType.LEAK, TaskState.NOT_STARTED, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, "B20261124", null);
        assertTrue(queued.pendingSync());
        assertFalse(order(null).pendingSync());
    }

    @Test
    void 未知类型码不静默归一() {
        assertNull(TaskType.of("99"));
        assertNull(TaskState.of("99"));
        assertEquals(TaskType.UNKNOWN, TaskType.UNKNOWN);
        assertFalse(TaskType.UNKNOWN.supportsAccept());
    }

    @Test
    void 计划线不支持接单_支持结单() {
        assertFalse(TaskType.INSPECT_PLAN.supportsAccept());
        assertTrue(TaskType.INSPECT_PLAN.supportsFinish());
        assertTrue(TaskType.LEAK.supportsAccept());
    }
}
