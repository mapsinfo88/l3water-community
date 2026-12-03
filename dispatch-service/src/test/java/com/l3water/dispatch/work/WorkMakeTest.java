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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkMakeTest {

    private FakeWorkQuery db;
    private FakeBpm bpm;
    private InMemoryWorkCompensation comp;
    private WorkTaskService service;

    @BeforeEach
    void setUp() {
        db = new FakeWorkQuery();
        bpm = new FakeBpm();
        comp = new InMemoryWorkCompensation();
        WorkFlowProperties flow = new WorkFlowProperties();
        flow.setWork(Map.of(
                "leak", "v-leak", "equip", "v-equip", "repair", "v-repair",
                "ill-run-water", "v-ill", "location", "v-loc", "water-supply", "v-water"));
        service = new WorkTaskService(db, bpm, flow,
                new com.l3water.dispatch.timeout.DeadlinePolicy(), comp);
    }

    @Test
    @DisplayName("正常派单：先插单再起流程，最后回写 process_id")
    void 正常派单() {
        Map<String, Object> form = new HashMap<>();
        form.put("operator", "u1");
        form.put("code", "L-001");

        var r = service.make(WorkDomain.LEAK, form, "E-1", null, null, "u1");

        assertTrue(r.ok);
        assertEquals(1, db.inserts.size(), "应先插一张单");
        assertEquals(List.of("start:v-leak"), bpm.calls, "起流程用该域的 versionId");
        assertEquals(1, db.updates.size());
        assertEquals("PI-NEW", db.updates.get(0).get("process_id"));
        assertEquals(0, comp.records.size(), "成功路径不写台账");
    }

    @Test
    @DisplayName("起流程失败：回失败并点名单号，不回写 process_id")
    void 起流程失败() {
        Map<String, Object> form = new HashMap<>();
        form.put("operator", "u1");
        form.put("code", "L-002");
        bpm.startOk = false;

        var r = service.make(WorkDomain.LEAK, form, "E-1", null, null, "u1");

        assertFalse(r.ok);
        assertTrue(r.message.contains("流程未启动"), "实际: " + r.message);
        assertTrue(r.message.contains("L-002"), "必须点名是哪张单要清理，实际: " + r.message);
        assertEquals(1, db.inserts.size(), "单已落库（结构性：businessKey 需要它）");
        assertEquals(0, db.updates.size(), "流程没起来就不该写 process_id");
        assertEquals(0, comp.records.size(), "这一路径已由明确提示兜住，不进台账");
    }

    @Test
    @DisplayName("【核心】process_id 回写 0 行：留痕但**仍回成功**（回失败会重复派单）")
    void 回写为零行留痕且仍成功() {
        Map<String, Object> form = new HashMap<>();
        form.put("operator", "u1");
        db.updateAffected = 0;

        var r = service.make(WorkDomain.EQUIP, form, "E-1", null, null, "u1");

        assertTrue(r.ok, "流程已起、任务已派人；回失败会让客户端重派成重复单");
        assertEquals(1, comp.records.size(), "必须留痕");
        String[] rec = comp.records.get(0);
        assertEquals("EQUIP", rec[0]);
        assertEquals("make", rec[2]);
        assertEquals("process_id", rec[3], "待补写的列");
        assertEquals("PI-NEW", rec[4], "补写的值就是流程实例号");
    }

    @Test
    @DisplayName("process_id 回写抛异常：先留痕再抛出（与原行为一致）")
    void 回写异常留痕后抛出() {
        Map<String, Object> form = new HashMap<>();
        form.put("operator", "u1");
        db.throwOnUpdate = true;

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> service.make(WorkDomain.LEAK, form, "E-1", null, null, "u1"));

        assertEquals(1, comp.records.size());
        assertEquals("process_id", comp.records.get(0)[3]);
    }

    @Test
    @DisplayName("重放 process_id：补写成功后标 done")
    void 重放补写() {
        comp.record(null, WorkDomain.LEAK, "L-1", "make", "process_id", "PI-9", null, "PI-9",
                "业务写入影响 0 行", "u1");
        db.updateAffected = 1;

        int ok = new WorkCompensationReplay(db, comp).replay(10);

        assertEquals(1, ok);
        assertEquals(1, comp.done.size());
        assertEquals("PI-9", db.updates.get(0).get("process_id"));
    }

    private static final class FakeWorkQuery implements WorkQueryPort {

        final List<Map<String, Object>> inserts = new ArrayList<>();
        final List<Map<String, Object>> updates = new ArrayList<>();
        int updateAffected = 1;
        boolean throwOnUpdate = false;

        @Override
        public Map<String, Object> selectRow(WorkDomain domain, String id) {
            return null;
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
            return Set.of("process_id", "task_state", "deadline");
        }

        @Override
        public int columnLength(WorkDomain domain, String column) {
            return Integer.MAX_VALUE;
        }

        @Override
        public int insertRow(WorkDomain domain, Map<String, Object> cols) {
            inserts.add(new LinkedHashMap<>(cols));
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
        boolean startOk = true;

        @Override
        public Map<String, Object> start(String versionId, String businessKey, String userId,
                                         Map<String, Object> variables) {
            calls.add("start:" + versionId);
            Map<String, Object> m = new HashMap<>();
            m.put("result", startOk ? "success" : "fail");
            if (startOk) {
                m.put("processInstanceId", "PI-NEW");
                m.put("taskId", "T-NEW");
            } else {
                m.put("message", "引擎拒绝");
            }
            return m;
        }
    }
}
