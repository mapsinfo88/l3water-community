package com.l3water.dispatch.work;

import com.l3water.dispatch.bpm.BpmClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkAcceptCompensationTest {

    private FakeWorkQuery db;
    private FakeBpm bpm;
    private InMemoryWorkCompensation comp;
    private WorkTaskService service;

    @BeforeEach
    void setUp() {
        db = new FakeWorkQuery();
        bpm = new FakeBpm();
        comp = new InMemoryWorkCompensation();
        service = new WorkTaskService(db, bpm, new WorkFlowProperties(),
                new com.l3water.dispatch.timeout.DeadlinePolicy(), comp);
    }

    @Test
    @DisplayName("写库影响 0 行：登记台账，对外仍回成功")
    void 零行登记台账() {
        db.row = row("1", "PI-1");
        db.updateAffected = 0;

        var r = service.accept(WorkDomain.LEAK, "L1", null, "U1");

        assertTrue(r.ok, "对外仍回成功：流程已前进，回失败会让客户端反复重试");
        assertEquals(1, comp.records.size(), "应登记一条残留");
        String[] rec = comp.records.get(0);
        assertEquals("LEAK", rec[0]);
        assertEquals("L1", rec[1]);
        assertEquals("accept", rec[2]);
        assertEquals("task_state", rec[3]);
        assertEquals("2", rec[4]);
    }

    @Test
    @DisplayName("写库抛异常：先登记台账，再照旧抛出")
    void 异常登记后抛出() {
        db.row = row("1", "PI-1");
        db.throwOnUpdate = true;

        assertThrows(IllegalStateException.class,
                () -> service.accept(WorkDomain.LEAK, "L1", null, "U1"));

        assertEquals(1, comp.records.size(), "异常路径也必须留痕");
        assertEquals("accept", comp.records.get(0)[2]);
    }

    @Test
    @DisplayName("正常写入成功：不产生任何台账记录")
    void 成功不记台账() {
        db.row = row("1", "PI-1");

        var r = service.accept(WorkDomain.LEAK, "L1", null, "U1");

        assertTrue(r.ok);
        assertEquals(0, comp.records.size(), "成功路径不写表，空表才是运维想看到的状态");
    }

    @Test
    @DisplayName("重放：补写成功标 done")
    void 重放成功() {
        comp.record(null, WorkDomain.EQUIP, "E1", "accept", "task_state", "2", null, "PI-9",
                "业务写入影响 0 行", "U1");
        db.updateAffected = 1;

        WorkCompensationReplay replay = new WorkCompensationReplay(db, comp);
        int ok = replay.replay(10);

        assertEquals(1, ok);
        assertEquals(1, comp.done.size());
        assertEquals("task_state", db.updates.get(0).keySet().iterator().next());
        assertEquals("2", db.updates.get(0).get("task_state"));
    }

    @Test
    @DisplayName("重放：补写仍 0 行则不标 done（工单可能已被删）")
    void 重放零行不标完成() {
        comp.record(null, WorkDomain.EQUIP, "E1", "accept", "task_state", "2", null, "PI-9",
                "业务写入影响 0 行", "U1");
        db.updateAffected = 0;

        int ok = new WorkCompensationReplay(db, comp).replay(10);

        assertEquals(0, ok);
        assertEquals(0, comp.done.size());
    }

    @Test
    @DisplayName("拒单写库 0 行：登记台账（动作 refuse）")
    void 拒单零行登记() {
        db.row = row("1", "PI-1");
        db.updateAffected = 0;

        var r = service.refuse(WorkDomain.LEAK, "L1", null, "U1");

        assertTrue(r.ok);
        assertEquals(1, comp.records.size());
        assertEquals("refuse", comp.records.get(0)[2]);
        assertEquals("task_state", comp.records.get(0)[3]);
        assertEquals("-1", comp.records.get(0)[4], "拒单目标态是 -1");
    }

    @Test
    @DisplayName("完工写库 0 行：两列各登记一行（task_state + finish_time）")
    void 完工零行登记两列() {
        db.row = row("2", "PI-1");
        db.updateAffected = 0;

        var r = service.finishMobile(WorkDomain.LEAK, "L1", null, "U1");

        assertTrue(r.ok);
        assertEquals(2, comp.records.size(), "多列写必须逐列登记，否则只补得上第一列");
        List<String> cols = new ArrayList<>();
        for (String[] rec : comp.records) {
            assertEquals("finish", rec[2]);
            cols.add(rec[3]);
        }
        assertTrue(cols.contains("task_state") && cols.contains("finish_time"), "实际列: " + cols);

        for (String[] rec : comp.records) {
            if ("finish_time".equals(rec[3])) {
                assertTrue(rec[4].matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}"),
                        "finish_time 必须是 yyyy-MM-dd HH:mm:ss，实际=" + rec[4]);
            }
        }
    }

    @Test
    @DisplayName("结单写库 0 行：登记台账（动作 confirm）")
    void 结单零行登记() {
        db.row = row("4", "PI-1");
        db.updateAffected = 0;

        var r = service.finishTask(WorkDomain.LEAK, "L1", null, "U1");

        assertTrue(r.ok);
        assertEquals(1, comp.records.size());
        assertEquals("confirm", comp.records.get(0)[2]);
        assertEquals("5", comp.records.get(0)[4], "结单目标态是 5");
    }

    @Test
    @DisplayName("提交表单写库 0 行：登记整表单快照，仍回业务失败")
    void 提交表单零行登记快照() {
        db.row = row("2", "PI-1");
        db.updateAffected = 0;
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("remark", "现场已处理");
        form.put("device_status", "1");

        var r = service.submitMobile(WorkDomain.LEAK, "L1", form, null, null, "U1");

        assertFalse(r.ok, "submitMobile 原本就会检查影响行数并回失败，保持原行为");
        assertEquals(1, comp.records.size());
        String[] rec = comp.records.get(0);
        assertEquals("submit", rec[2]);
        assertEquals("form", rec[3], "整表单快照行的列标记");
        assertTrue(rec[6] != null && rec[6].contains("remark"), "快照应含表单列：" + rec[6]);
        assertTrue(rec[6].contains("task_state"), "快照应含状态列");
    }

    @Test
    @DisplayName("提交表单写库异常：登记快照后照旧抛出")
    void 提交表单异常登记后抛出() {
        db.row = row("2", "PI-1");
        db.throwOnUpdate = true;
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("remark", "x");

        assertThrows(IllegalStateException.class,
                () -> service.submitMobile(WorkDomain.LEAK, "L1", form, null, null, "U1"));

        assertEquals(1, comp.records.size());
        assertEquals("form", comp.records.get(0)[3]);
    }

    @Test
    @DisplayName("重放表单快照：还原成 Map 后仍走 updateRow（列白名单在那层把关）")
    void 重放表单快照() {
        comp.recordForm(null, WorkDomain.LEAK, "L1", "submit",
                "{\"remark\":\"现场已处理\",\"task_state\":\"3\"}", "PI-1", "写库失败", "U1");
        db.updateAffected = 1;

        int ok = new WorkCompensationReplay(db, comp).replay(10);

        assertEquals(1, ok);
        assertEquals(1, comp.done.size());
        Map<String, Object> cols = db.updates.get(0);
        assertEquals("现场已处理", cols.get("remark"));
        assertEquals("3", cols.get("task_state"));
    }

    @Test
    @DisplayName("重放表单快照：JSON 损坏不崩，记失败原因")
    void 重放快照损坏不崩() {
        comp.recordForm(null, WorkDomain.LEAK, "L1", "submit", "{不是JSON", "PI-1", "x", "U1");

        int ok = new WorkCompensationReplay(db, comp).replay(10);

        assertEquals(0, ok);
        assertEquals(0, comp.done.size());
        assertEquals(0, db.updates.size(), "解析失败时绝不能拿半截数据去写库");
    }

    private static Map<String, Object> row(String state, String processId) {
        Map<String, Object> m = new HashMap<>();
        m.put("task_state", state);
        m.put("process_id", processId);
        return m;
    }

    private static final class FakeWorkQuery implements WorkQueryPort {

        Map<String, Object> row;
        int updateAffected = 1;
        boolean throwOnUpdate = false;
        final List<Map<String, Object>> updates = new ArrayList<>();

        @Override
        public Map<String, Object> selectRow(WorkDomain domain, String id) {
            return row;
        }

        @Override
        public int updateRow(WorkDomain domain, String id, Map<String, Object> cols) {
            if (throwOnUpdate) {
                throw new IllegalStateException("模拟写库异常");
            }
            updates.add(new LinkedHashMap<>(cols));
            return updateAffected;
        }

        @Override
        public Set<String> columns(WorkDomain domain) {
            return Set.of("task_state");
        }

        @Override
        public int insertRow(WorkDomain domain, Map<String, Object> cols) {
            return 1;
        }

        @Override
        public int updateEventAfterSend(String eventId, String sendType, Date sendTime) {
            return 1;
        }

        @Override
        public int updateEventFinishTime(String eventId, Date finishTime) {
            return 1;
        }

        @Override
        public int replaceCutWaterReasons(String cutWaterId, List<String> reasonTypes) {
            return 1;
        }

        @Override
        public int linkParent(WorkDomain parentDomain, String parentId, String childColumn,
                              String childId) {
            return 1;
        }

        @Override
        public String nextBatchNum() {
            return "B1";
        }

        @Override
        public int insertAttachment(Map<String, Object> attachment) {
            return 1;
        }

        @Override
        public List<String> attachmentsOf(String batchNum) {
            return List.of();
        }
    }

    private static final class FakeBpm extends BpmClient {

        @Override
        public List<Map<String, Object>> activeTasks(String processInstanceId) {
            Map<String, Object> t = new HashMap<>();
            t.put("taskId", "T-1");
            return List.of(t);
        }

        @Override
        public Map<String, Object> claim(String taskId, String userId) {
            return Map.of("result", "success");
        }

        @Override
        public Map<String, Object> complete(String taskId, String userId,
                                            Map<String, Object> variables) {
            Map<String, Object> m = new HashMap<>();
            m.put("result", "success");
            m.put("taskId", "T-NEXT");
            return m;
        }
    }
}
