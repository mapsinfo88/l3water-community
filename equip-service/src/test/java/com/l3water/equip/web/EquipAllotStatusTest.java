package com.l3water.equip.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.l3water.equip.bpm.BpmClient;
import com.l3water.equip.bpm.EquipTaskIndex;
import com.l3water.equip.query.EquipQueryPort;

class EquipAllotStatusTest {

    @Test
    void 派工写入的任务状态是未执行而不是未分配() {
        EquipQueryPort query = mock(EquipQueryPort.class);
        BpmClient bpm = mock(BpmClient.class);
        EquipTaskIndex index = mock(EquipTaskIndex.class);

        when(query.taskStatusValue("1")).thenReturn("未执行");
        when(query.assignEquipTask(anyString(), anyString(), any())).thenReturn(1);
        when(bpm.complete(anyString(), anyString(), anyMap()))
                .thenReturn(Map.<String, Object>of("result", "success"));

        EquipController controller = new EquipController(query, bpm, index);
        Map<String, String> form = new HashMap<>();
        form.put("equipPlanIdEquipTaskIdGzlTaskIdJson",
                "[{\"equipTaskId\":\"E1\",\"equipPlanId\":\"P1\",\"taskId\":\"TK1\"}]");
        form.put("equipManId", "U1");

        Map<String, String> resp = controller.go2EquipTaskAllot(form, null);
        assertEquals("success", resp.get("result"), resp.toString());

        ArgumentCaptor<String> status = ArgumentCaptor.forClass(String.class);
        verify(query).assignEquipTask(org.mockito.ArgumentMatchers.eq("E1"),
                org.mockito.ArgumentMatchers.eq("U1"), status.capture());
        assertEquals("未执行", status.getValue());
        verify(query).taskStatusValue("1");
    }
}
