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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkAcceptCharacterizationTest {

    private FakeWorkQuery db;
    private FakeBpm bpm;
    private WorkTaskService service;

    @BeforeEach
    void setUp() {
        db = new FakeWorkQuery();
        bpm = new FakeBpm();
        service = new WorkTaskService(db, bpm, new WorkFlowProperties());
    }

    @Test
    @DisplayName("单不存在：直接失败，不碰 BPM、不写库")
    void 不存在() {
        db.row = null;

        var r = service.accept(WorkDomain.LEAK, "L404", null, "U1");

        assertFalse(r.ok);
        assertEquals("该任务单不存在", r.message);
        assertEquals(0, bpm.calls.size(), "不应调用 BPM");
        assertEquals(0, db.updates.size(), "不应写库");
    }

    @Test
    @DisplayName("已接单再点接单：幂等成功（弱网重试不能把作业钉死）")
    void 重复接单幂等() {
        db.row = row("2", "PI-1");

        var r = service.accept(WorkDomain.LEAK, "L1", null, "U1");

        assertTrue(r.ok);
        assertEquals("任务提交成功！", r.message);

        assertEquals(List.of("activeTasks:PI-1"), bpm.calls, "只查节点，不推流程");
        assertEquals(0, db.updates.size(), "幂等分支不应再写库");
    }

    @Test
    @DisplayName("终态（3/4/5）一律拒接，不允许状态倒退")
    void 终态拒接() {
        for (String terminal : List.of("3", "4", "5")) {
            db = new FakeWorkQuery();
            bpm = new FakeBpm();
            service = new WorkTaskService(db, bpm, new WorkFlowProperties());
            db.row = row(terminal, "PI-1");

            var r = service.accept(WorkDomain.LEAK, "L1", null, "U1");

            assertFalse(r.ok, "state=" + terminal + " 应拒绝");
            assertEquals("该任务单已经完成，无需再接单", r.message);
            assertEquals(0, bpm.calls.size());
            assertEquals(0, db.updates.size());
        }
    }

    @Test
    @DisplayName("正常接单：先 claim+complete，再写 task_state=2")
    void 正常接单() {
        db.row = row("1", "PI-1");
        bpm.activeTaskId = "T-9";

        var r = service.accept(WorkDomain.LEAK, "L1", null, "U1");

        assertTrue(r.ok);
        assertEquals(List.of("activeTasks:PI-1", "claim:T-9", "complete:T-9"), bpm.calls,
                "顺序固定：先查当前节点，再认领，最后办结");
        assertEquals(1, db.updates.size());
        assertEquals("2", db.updates.get(0).get("task_state"), "接单后状态应为 2");
    }

    @Test
    @DisplayName("没有待办节点（无 process_id）：拒绝，不写库")
    void 无流程节点() {
        db.row = row("1", null);

        var r = service.accept(WorkDomain.LEAK, "L1", null, "U1");

        assertFalse(r.ok);
        assertTrue(r.message.contains("不属于你办理"), "实际消息: " + r.message);
        assertEquals(0, db.updates.size());
    }

    @Test
    @DisplayName("BPM 办结失败：不写业务表（先推流程、后写库是有意为之）")
    void BPM失败不写库() {
        db.row = row("1", "PI-1");
        bpm.activeTaskId = "T-9";
        bpm.completeOk = false;

        var r = service.accept(WorkDomain.LEAK, "L1", null, "U1");

        assertFalse(r.ok);
        assertTrue(r.message.contains("未成功提交到下一节点"), "实际消息: " + r.message);
        assertEquals(0, db.updates.size(), "BPM 失败时绝不能写库");
    }

    @Test
    @DisplayName("【已知缺陷】写库影响 0 行时仍回成功：BPM 已推进、业务状态没落库")
    void 写库零行仍回成功() {
        db.row = row("1", "PI-1");
        bpm.activeTaskId = "T-9";
        db.updateAffected = 0;

        var r = service.accept(WorkDomain.LEAK, "L1", null, "U1");

        assertTrue(r.ok, "现状是回成功");
        assertEquals("T-NEXT", r.nextTaskId, "nextTaskId 来自 complete 的返回，与写库是否命中无关");
        assertEquals(1, db.updates.size());

        assertTrue(true, "改造前必须先决定：失败时是否补偿（terminate 流程）或记补偿台账");
    }

    private static Map<String, Object> row(String state, String processId) {
        Map<String, Object> m = new HashMap<>();
        m.put("task_state", state);
        m.put("process_id", processId);
        m.put("leak_id", "L1");
        return m;
    }

    private static final class FakeWorkQuery implements com.l3water.dispatch.work.WorkQueryPort {

        Map<String, Object> row;
        int updateAffected = 1;
        final List<Map<String, Object>> updates = new ArrayList<>();

        @Override
        public Map<String, Object> selectRow(WorkDomain domain, String id) {
            return row;
        }

        @Override
        public int updateRow(WorkDomain domain, String id, Map<String, Object> cols) {
            updates.add(new LinkedHashMap<>(cols));
            return updateAffected;
        }

        @Override
        public java.util.Set<String> columns(WorkDomain domain) {

            return java.util.Set.of("task_state", "operator");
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

        final List<String> calls = new ArrayList<>();
        String activeTaskId = "T-1";
        boolean completeOk = true;

        @Override
        public List<Map<String, Object>> activeTasks(String processInstanceId) {
            calls.add("activeTasks:" + processInstanceId);
            Map<String, Object> t = new HashMap<>();
            t.put("taskId", activeTaskId);
            return List.of(t);
        }

        @Override
        public Map<String, Object> claim(String taskId, String userId) {
            calls.add("claim:" + taskId);
            return Map.of("result", "success");
        }

        @Override
        public Map<String, Object> complete(String taskId, String userId,
                                            Map<String, Object> variables) {
            calls.add("complete:" + taskId);
            Map<String, Object> m = new HashMap<>();
            m.put("result", completeOk ? "success" : "fail");
            m.put("taskId", completeOk ? "T-NEXT" : null);
            return m;
        }
    }
}
