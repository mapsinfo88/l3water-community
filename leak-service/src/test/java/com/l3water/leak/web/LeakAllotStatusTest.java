package com.l3water.leak.web;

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
import org.springframework.beans.factory.ObjectProvider;

import com.l3water.leak.bpm.BpmClient;
import com.l3water.leak.bpm.LeakTaskIndex;
import com.l3water.leak.query.LeakQueryPort;

class LeakAllotStatusTest {

    @Test
    void 派工写入的任务状态是未执行而不是未分配() {
        LeakQueryPort query = mock(LeakQueryPort.class);
        BpmClient bpm = mock(BpmClient.class);
        LeakTaskIndex index = mock(LeakTaskIndex.class);

        when(query.taskStatusValue("1")).thenReturn("未执行");
        when(query.resolveProcessInstanceId("TK1")).thenReturn("PI1");
        when(query.assignLeakTask(anyString(), anyString(), any())).thenReturn(1);
        when(query.updateLeakPlanFlow(anyString(), any(), any(), any(), any())).thenReturn(1);
        when(bpm.complete(anyString(), anyString(), anyMap()))
                .thenReturn(Map.<String, Object>of("result", "success", "processInstanceId", "PI1"));

        @SuppressWarnings("unchecked")
        ObjectProvider<org.springframework.transaction.PlatformTransactionManager> tx =
                mock(ObjectProvider.class);
        when(tx.getIfAvailable()).thenReturn(null);

        LeakController controller = new LeakController(query, bpm, index, tx);
        Map<String, String> form = new HashMap<>();
        form.put("leakPlanIdleakTaskIdGzlTaskIdJson",
                "[{\"leakTaskId\":\"T1\",\"leakPlanId\":\"P1\",\"taskId\":\"TK1\"}]");
        form.put("leakManId", "U1");

        Map<String, String> resp = controller.go2LeakTaskAllot(form, null);
        assertEquals("success", resp.get("result"), resp.toString());

        ArgumentCaptor<String> status = ArgumentCaptor.forClass(String.class);
        verify(query).assignLeakTask(org.mockito.ArgumentMatchers.eq("T1"),
                org.mockito.ArgumentMatchers.eq("U1"), status.capture());
        assertEquals("未执行", status.getValue());
        verify(query).taskStatusValue("1");
    }
}
