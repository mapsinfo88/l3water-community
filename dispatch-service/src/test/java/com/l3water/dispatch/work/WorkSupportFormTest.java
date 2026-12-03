package com.l3water.dispatch.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class WorkSupportFormTest {

    private static WorkSupport support(Set<String> columns) {
        WorkQueryPort db = mock(WorkQueryPort.class);
        when(db.columns(WorkDomain.ILL_RUN_WATER)).thenReturn(columns);
        return new WorkSupport(db);
    }

    @Test
    void camelCaseReachesLegacyColumnWhoseUnderscoresMissTheHump() {
        WorkSupport s = support(Set.of("riunwateform_id", "is_breakrun", "task_state", "remark"));

        Map<String, Object> out = s.form(WorkDomain.ILL_RUN_WATER, Map.of(
                "isBreakRun", "1",
                "riunwateformId", "T1",
                "Task_State", "3"));

        assertEquals("1", out.get("is_breakrun"), "isBreakRun 必须落到 Is_BreakRun");
        assertEquals("T1", out.get("riunwateform_id"));
        assertEquals("3", out.get("task_state"));
    }

    @Test
    void unknownFieldIsStillDropped() {
        WorkSupport s = support(Set.of("riunwateform_id", "is_breakrun"));
        Map<String, Object> out = s.form(WorkDomain.ILL_RUN_WATER, Map.of("noSuchColumn", "x", "remark", ""));
        assertFalse(out.containsKey("nosuchcolumn"));
        assertFalse(out.containsKey("remark"), "空串不落库");
    }
}
