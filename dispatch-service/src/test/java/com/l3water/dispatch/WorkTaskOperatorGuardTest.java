package com.l3water.dispatch;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.l3water.dispatch.bpm.BpmClient;
import com.l3water.dispatch.work.WorkDomain;
import com.l3water.dispatch.work.WorkFlowProperties;
import com.l3water.dispatch.work.WorkQueryPort;
import com.l3water.dispatch.work.WorkTaskService;

class WorkTaskOperatorGuardTest {

    private WorkQueryPort db;
    private BpmClient bpm;
    private WorkTaskService tasks;

    @BeforeEach
    void setUp() {
        db = mock(WorkQueryPort.class);
        bpm = mock(BpmClient.class);
        WorkFlowProperties flow = new WorkFlowProperties();
        flow.setWork(Map.of(
                "leak", "v-leak", "equip", "v-equip", "repair", "v-repair",
                "ill-run-water", "v-ill", "location", "v-loc", "water-supply", "v-water"));
        tasks = new WorkTaskService(db, bpm, flow);
    }

    @Test
    void makeFromEventWithoutOperatorFailsFast() {
        WorkTaskService.R r = tasks.make(WorkDomain.LEAK, Map.of(), "E-1",
                null, null, "u1");
        assertFalse(r.ok, "没接单人却派单成功");
        assertTrue(r.message.contains("接单人"), "提示应点明接单人，实际: " + r.message);
        verify(db, never()).insertRow(any(), any());
        verify(bpm, never()).start(anyString(), anyString(), anyString(), any());
    }

    @Test
    void makeFromEventWithBlankOperatorFailsFast() {
        WorkTaskService.R r = tasks.make(WorkDomain.EQUIP, Map.of("operator", ""), "E-2",
                null, null, "u1");
        assertFalse(r.ok);
        verify(db, never()).insertRow(any(), any());
    }

    @Test
    void makeFromParentStillAllowedWithoutOperator() {
        whenInsertReturnsOne();
        whenBpmStarts();
        WorkTaskService.R r = tasks.make(WorkDomain.EQUIP, Map.of(), "E-3",
                "LEAK", "parent-1", "u1");
        assertTrue(r.ok, "父单发子单不应被 operator 校验拦住");
    }

    private void whenInsertReturnsOne() {
        org.mockito.Mockito.when(db.insertRow(any(), any())).thenReturn(1);
    }

    private void whenBpmStarts() {
        org.mockito.Mockito.when(bpm.start(anyString(), anyString(), anyString(), any()))
                .thenReturn(Map.of("result", "success", "processInstanceId", "PI-1", "taskId", "T-1"));
    }
}
