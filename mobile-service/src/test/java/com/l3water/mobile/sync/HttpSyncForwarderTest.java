package com.l3water.mobile.sync;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import com.l3water.mobile.config.MobileRoutesProperties;

class HttpSyncForwarderTest {

    private final RestTemplate rest = mock(RestTemplate.class);
    private final MobileRoutesProperties routes = new MobileRoutesProperties();

    HttpSyncForwarderTest() {
        routes.setUpstream(Map.of("dispatch", "http://localhost:8187/vdms"));
        routes.setRoutes(Map.of("6", "dispatch:/workIllRunWater/submitIllRunWaterMobile"
                + ":/workIllRunWater/finishIllRunWaterMobile"
                + ":/workIllRunWater/acceptIllRunWaterTask"
                + ":/workIllRunWater/refuseIllRunWaterTask"));
    }

    private static SyncItem finishItem() {
        return new SyncItem("6", "T1", "finish", Map.of("riunwateformId", "T1"), 1L);
    }

    @Test
    void failedItemIsForwardedAgainInsteadOfReplayed() {
        HttpSyncForwarder forwarder = new HttpSyncForwarder(rest, routes);

        when(rest.postForEntity(anyString(), any(), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("code", 1, "msg", "当前账号未被授权该模块（DISPATCH）")));

        SyncPort.BatchResult first = forwarder.submit("u1", "Bearer t", "B1", List.of(finishItem()));
        assertFalse(first.results().get(0).ok(), "首次应当失败");
        assertFalse(first.duplicate(), "首次不是回放");

        when(rest.postForEntity(anyString(), any(), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("result", "success")));

        SyncPort.BatchResult second = forwarder.submit("u1", "Bearer t", "B1", List.of(finishItem()));
        assertTrue(second.results().get(0).ok(), "失败项必须重新转发");
        assertFalse(second.duplicate(), "有失败项时不可能是整批回放");
        verify(rest, times(2)).postForEntity(anyString(), any(), eq(Map.class));

        SyncPort.BatchResult third = forwarder.submit("u1", "Bearer t", "B1", List.of(finishItem()));
        assertTrue(third.duplicate(), "整批已成功应直接回放");
        assertTrue(third.results().get(0).ok());
        verify(rest, times(2)).postForEntity(anyString(), any(), eq(Map.class));
    }

    @Test
    void partiallySuccessfulBatchOnlyReplaysTheSuccessfulHalf() {
        HttpSyncForwarder forwarder = new HttpSyncForwarder(rest, routes);
        SyncItem submit = new SyncItem("6", "T1", "submit", Map.of("riunwateformId", "T1"), 1L);
        SyncItem finish = new SyncItem("6", "T1", "finish", Map.of("riunwateformId", "T1"), 1L);

        when(rest.postForEntity(anyString(), any(), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("result", "success")))
                .thenReturn(ResponseEntity.ok(Map.of("code", 1, "msg", "请先接单，再继续操作")));

        SyncPort.BatchResult first = forwarder.submit("u1", "Bearer t", "B2", List.of(submit, finish));
        assertTrue(first.results().get(0).ok());
        assertFalse(first.results().get(1).ok());

        when(rest.postForEntity(anyString(), any(), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("result", "success")));
        SyncPort.BatchResult second = forwarder.submit("u1", "Bearer t", "B2", List.of(submit, finish));
        assertTrue(second.results().get(0).ok());
        assertTrue(second.results().get(1).ok());
        verify(rest, times(3)).postForEntity(anyString(), any(), eq(Map.class));
    }
}
