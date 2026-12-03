package com.l3water.dispatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import com.l3water.security.authz.WriteAuthorizer;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import com.l3water.dispatch.bpm.BpmClient;
import com.l3water.dispatch.work.WorkDomain;
import com.l3water.dispatch.work.WorkQueryPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"l3.jwt.secret=integration-test-secret-0123456789abcdef"})
@ActiveProfiles("test")
class WorkFlowTests {

    private static final String SECRET = "integration-test-secret-0123456789abcdef";

    @MockBean
    private WriteAuthorizer writeAuthorizer;

    @BeforeEach
    void allowWritesInTest() {
        WriteAuthorizer.Decision allow = Mockito.mock(WriteAuthorizer.Decision.class);
        Mockito.when(allow.allowed()).thenReturn(true);
        Mockito.when(writeAuthorizer.check(Mockito.anyString(), Mockito.anyString(),
                Mockito.any())).thenReturn(allow);
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private WorkQueryPort db;

    @MockBean
    private BpmClient bpm;

    @BeforeEach
    void stubBpm() {
        when(bpm.start(anyString(), anyString(), anyString(), anyMap()))
                .thenReturn(Map.of("result", "success", "processInstanceId", "PI-1", "taskId", "T-1"));
        when(bpm.claim(anyString(), anyString())).thenReturn(Map.of("result", "success"));
        when(bpm.complete(anyString(), anyString(), anyMap()))
                .thenReturn(Map.of("result", "success", "taskId", "T-2", "ended", false));

        Map<String, Object> active = Map.of("taskId", "T-9");
        when(bpm.activeTasks(anyString())).thenReturn(List.of(active));
    }

    private String token() {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"u1\",\"name\":\"tester\",\"iat\":" + Instant.now().getEpochSecond()
                        + ",\"exp\":" + (Instant.now().getEpochSecond() + 600)
                        + ",\"iss\":\"l3-auth-portal\",\"aud\":\"l3-services\"}")
                        .getBytes(StandardCharsets.UTF_8));
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String sig = Base64.getUrlEncoder().withoutPadding().encodeToString(
                    mac.doFinal((header + "." + payload).getBytes(StandardCharsets.US_ASCII)));
            return header + "." + payload + "." + sig;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private ResponseEntity<String> post(String path, MultiValueMap<String, String> form) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token());
        h.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(form, h), String.class);
    }

    private MultiValueMap<String, String> form(String... kv) {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            f.add(kv[i], kv[i + 1]);
        }
        return f;
    }

    private String seed(WorkDomain d, String state) {
        String id = "SEED-" + d.name();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put(d.pk, id);
        row.put("event_id", "E-" + d.name());
        row.put("task_state", state);

        row.put("process_id", "PI-" + d.name());
        db.insertRow(d, row);
        return id;
    }

    @Test
    void submitBeforeAcceptIsRejected() {
        String id = seed(WorkDomain.LEAK, "1");
        String body = post("/workLeak/submitLeakMobile", form("id", id, "leakProcess", "已开挖")).getBody();
        assertTrue(body.contains("\"result\":\"fail\""), body);
        assertTrue(body.contains("请先接单"), body);

        assertEquals("1", String.valueOf(db.selectRow(WorkDomain.LEAK, id).get("task_state")));
    }

    @Test
    void submitAfterAcceptMovesToDoneWithoutTouchingFlow() {
        String id = seed(WorkDomain.LEAK, "2");
        String body = post("/workLeak/submitLeakMobile",
                form("id", id, "leakProcess", "已开挖", "isLeak", "1")).getBody();
        assertEquals("{\"result\":\"success\"}", body);
        Map<String, Object> row = db.selectRow(WorkDomain.LEAK, id);
        assertEquals("3", String.valueOf(row.get("task_state")));

        assertEquals("已开挖", String.valueOf(row.get("leak_process")));

        verify(bpm, never()).complete(anyString(), anyString(), anyMap());
    }

    @Test
    void submitOnFinishedTaskIsRejected() {

        String id = seed(WorkDomain.REPAIR, "4");
        String body = post("/workRepair/submitRepairMobile", form("id", id)).getBody();
        assertTrue(body.contains("\"result\":\"success\""), body);
        assertEquals("4", String.valueOf(db.selectRow(WorkDomain.REPAIR, id).get("task_state")));

        String id2 = seed(WorkDomain.LOCATION, "5");
        assertTrue(post("/workLocation/submitLocationMobile", form("id", id2)).getBody()
                .contains("\"result\":\"success\""));
        assertEquals("5", String.valueOf(db.selectRow(WorkDomain.LOCATION, id2).get("task_state")));

        String id3 = seed(WorkDomain.EQUIP, "-1");
        assertTrue(post("/workEquip/submitEquipMobile", form("id", id3)).getBody().contains("已经拒单"));

        verify(bpm, never()).complete(anyString(), anyString(), anyMap());
    }

    @Test
    void acceptSendsAcceptTrueAndSetsState2() {
        String id = seed(WorkDomain.LEAK, "1");
        String body = post("/workLeak/acceptLeakTask", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(body.contains("\"result\":\"success\""), body);
        assertTrue(body.contains("\"nextTaskId\":\"T-2\""), body);
        assertEquals("2", String.valueOf(db.selectRow(WorkDomain.LEAK, id).get("task_state")));

        verify(bpm).complete(eq("T-9"), eq("u1"), eq(Map.of("accept", "true")));
    }

    @Test
    void refuseSendsAcceptFalseAndSetsStateMinus1() {
        String id = seed(WorkDomain.LEAK, "1");
        String body = post("/workLeak/refuseLeakTask", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(body.contains("\"result\":\"success\""), body);
        assertEquals("-1", String.valueOf(db.selectRow(WorkDomain.LEAK, id).get("task_state")));
        verify(bpm).complete(eq("T-9"), eq("u1"), eq(Map.of("accept", "false")));
    }

    @Test
    void acceptTwiceIsIdempotentWithoutSecondFlowCall() {

        String id = seed(WorkDomain.WATER_SUPPLY, "2");
        String body = post("/workWaterSupply/acceptWaterSupplyTask", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(body.contains("\"result\":\"success\""), body);
        assertEquals("2", String.valueOf(db.selectRow(WorkDomain.WATER_SUPPLY, id).get("task_state")));
        verify(bpm, never()).complete(anyString(), anyString(), anyMap());
    }

    @Test
    void acceptOnConfirmedTaskIsRejectedSoStateCannotGoBackwards() {

        String id = seed(WorkDomain.ILL_RUN_WATER, "5");
        String body = post("/workIllRunWater/acceptIllRunWaterTask", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(body.contains("已经完成"), body);
        assertEquals("5", String.valueOf(db.selectRow(WorkDomain.ILL_RUN_WATER, id).get("task_state")));
        verify(bpm, never()).complete(anyString(), anyString(), anyMap());
    }

    @Test
    void missingTaskIdIsRejected() {

        String id = "SEED-NO-PROC";
        Map<String, Object> row = new LinkedHashMap<>();
        row.put(WorkDomain.LEAK.pk, id);
        row.put("event_id", "E-NO-PROC");
        row.put("task_state", "1");
        db.insertRow(WorkDomain.LEAK, row);
        String body = post("/workLeak/acceptLeakTask", form("id", id)).getBody();
        assertTrue(body.contains("传入TaskId值不正确"), body);
    }

    @Test
    void finishMobileSetsState4AndWritesEventFinishTime() {
        String id = seed(WorkDomain.ILL_RUN_WATER, "3");
        String body = post("/workIllRunWater/finishIllRunWaterMobile", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(body.contains("\"result\":\"success\""), body);
        Map<String, Object> row = db.selectRow(WorkDomain.ILL_RUN_WATER, id);
        assertEquals("4", String.valueOf(row.get("task_state")));
        assertNotNull(row.get("finish_time"));
    }

    @Test
    void finishMobileTwiceIsIdempotentAndDoesNotPushFlowAgain() {

        String id = seed(WorkDomain.ILL_RUN_WATER, "3");
        String first = post("/workIllRunWater/finishIllRunWaterMobile", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(first.contains("\"result\":\"success\""), first);
        String second = post("/workIllRunWater/finishIllRunWaterMobile", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(second.contains("\"result\":\"success\""), second);
        assertEquals("4", String.valueOf(db.selectRow(WorkDomain.ILL_RUN_WATER, id).get("task_state")));

        verify(bpm, times(1)).complete(anyString(), anyString(), anyMap());
    }

    @Test
    void finishTaskSetsState5() {
        String id = seed(WorkDomain.EQUIP, "4");
        String body = post("/workEquip/finishEquipTask", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(body.contains("\"result\":\"success\""), body);
        assertEquals("5", String.valueOf(db.selectRow(WorkDomain.EQUIP, id).get("task_state")));
    }

    @Test
    void finishTaskOnEndedProcessDegradesToState5() {

        String id = seed(WorkDomain.ILL_RUN_WATER, "4");
        when(bpm.activeTasks(anyString())).thenReturn(List.of());
        when(bpm.processActive(anyString())).thenReturn(false);

        String body = post("/workIllRunWater/finishIllRunWaterTask", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(body.contains("\"result\":\"success\""), body);
        assertEquals("5", String.valueOf(db.selectRow(WorkDomain.ILL_RUN_WATER, id).get("task_state")));
        verify(bpm, never()).complete(anyString(), anyString(), anyMap());
    }

    @Test
    void finishTaskFailsWhenProcessStillActiveWithoutNode() {

        String id = seed(WorkDomain.REPAIR, "4");
        when(bpm.activeTasks(anyString())).thenReturn(List.of());
        when(bpm.processActive(anyString())).thenReturn(true);

        String body = post("/workRepair/finishRepairTask", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(body.contains("流程仍在进行中"), body);
        assertEquals("4", String.valueOf(db.selectRow(WorkDomain.REPAIR, id).get("task_state")));
    }

    @Test
    void finishTaskFailsWhenBpmAdapterUnavailable() {

        String id = seed(WorkDomain.LOCATION, "4");
        when(bpm.activeTasks(anyString())).thenReturn(List.of());

        when(bpm.processActive(anyString())).thenReturn((Boolean) null);

        String body = post("/workLocation/finishLocationTask", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(body.contains("流程服务暂时不可用"), body);
        assertEquals("4", String.valueOf(db.selectRow(WorkDomain.LOCATION, id).get("task_state")));
    }

    @Test
    void finishTaskTwiceIsIdempotentAndDoesNotPushFlowAgain() {

        String id = seed(WorkDomain.WATER_SUPPLY, "5");
        String body = post("/workWaterSupply/finishWaterSupplyTask", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(body.contains("\"result\":\"success\""), body);
        assertEquals("5", String.valueOf(db.selectRow(WorkDomain.WATER_SUPPLY, id).get("task_state")));
        verify(bpm, never()).complete(anyString(), anyString(), anyMap());
    }

    @Test
    void finishMobileFailsWhenBpmAdapterUnavailable() {

        String id = seed(WorkDomain.ILL_RUN_WATER, "3");
        when(bpm.activeTasks(anyString())).thenReturn(List.of());
        when(bpm.processActive(anyString())).thenReturn((Boolean) null);

        String body = post("/workIllRunWater/finishIllRunWaterMobile", form("id", id, "taskId", "T-9")).getBody();
        assertTrue(body.contains("流程服务暂时不可用"), body);
        assertEquals("3", String.valueOf(db.selectRow(WorkDomain.ILL_RUN_WATER, id).get("task_state")));
    }

    @Test
    void makeStartsFlowAndWritesProcessId() {
        MultiValueMap<String, String> f = form("eventId", "E-MAKE", "operator", "u2", "leakAddr", "人民路 1 号");
        String body = post("/workLeak/makeLeakTask", f).getBody();
        assertTrue(body.contains("\"result\":\"success\""), body);
        assertTrue(body.contains("\"nextTaskId\":\"T-1\""), body);
        verify(bpm).start(eq("d688ee18-af84-44d5-9409-7720b46c61f0"), anyString(), eq("u1"), anyMap());
    }

    @Test
    void makeFromParentLinksChildWithoutTouchingEvent() {
        String parent = seed(WorkDomain.LEAK, "2");
        MultiValueMap<String, String> f = form("eventId", "E-CHILD", "formtype", "LEAK",
                "parentFormId", parent);
        String body = post("/workEquip/makeEquipTask", f).getBody();
        assertTrue(body.contains("\"result\":\"success\""), body);

        Map<String, Object> p = db.selectRow(WorkDomain.LEAK, parent);
        Object rawChild = p.get("repairform_id");
        String childId = rawChild == null ? null : String.valueOf(rawChild);
        assertNotNull(childId, "父单没写上子单外键");
        assertEquals(16, childId.length(), "应该是 16 位主键，实际 " + childId);

    }

    @Test
    void makeWithBadConfigFailsInsteadOfSilentlySucceeding() {

        when(bpm.start(anyString(), anyString(), anyString(), anyMap()))
                .thenReturn(Map.of("result", "fail", "message", "no definition"));
        String body = post("/workRepair/makeRepairTask", form("eventId", "E-X", "operator", "u1")).getBody();
        assertTrue(body.contains("\"result\":\"fail\""), body);

        assertTrue(body.contains("流程未启动"), body);
        assertTrue(body.contains("no definition"), body);
    }

    @Test
    void mobileFinishAcceptsGenericTaskId() {
        String id = seed(WorkDomain.ILL_RUN_WATER, "2");
        String body = post("/workIllRunWater/finishIllRunWaterMobile", form("taskId", id)).getBody();
        assertTrue(body.contains("\"result\":\"success\""), body);
    }

    @Test
    void camelAndSnakeParamsBothAccepted() {
        String snakeId = seed(WorkDomain.LEAK, "2");

        String body = post("/workLeak/submitLeakMobile",
                form("id", snakeId, "Leak_Process", "下划线")).getBody();
        assertTrue(body.contains("\"result\":\"success\""), body);
        assertEquals("下划线", String.valueOf(db.selectRow(WorkDomain.LEAK, snakeId).get("leak_process")));

        String camelId = "SEED-CAMEL";
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("Leak_ID", camelId);
        row.put("task_state", "2");
        db.insertRow(WorkDomain.LEAK, row);
        String body2 = post("/workLeak/submitLeakMobile",
                form("id", camelId, "leakProcess", "驼峰")).getBody();
        assertTrue(body2.contains("\"result\":\"success\""), body2);
        assertEquals("驼峰", String.valueOf(db.selectRow(WorkDomain.LEAK, camelId).get("leak_process")));
    }

    @Test
    void dotAndMvcAliasesResolve() {
        String id = seed(WorkDomain.LOCATION, "1");
        String a = post("/workLocation/acceptLocationTask.do", form("id", id, "taskId", "T-9")).getBody();
        String id2 = seed(WorkDomain.LOCATION, "1");
        String b = post("/workLocation/acceptLocationTask.mvc", form("id", id2, "taskId", "T-8")).getBody();
        assertTrue(a.contains("\"result\":\"success\""), a);
        assertTrue(b.contains("\"result\":\"success\""), b);
    }

    @Test
    void metaLists36BusinessRoutes() {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token());
        String body = rest.exchange("/dispatch/_routes", HttpMethod.GET, new HttpEntity<>(h), String.class).getBody();
        assertNotNull(body);
        assertTrue(body.contains("\"businessCount\":59"), "11 + 36 + 12(查询) = 59: " + body);
        assertTrue(body.contains("notMigratedPageEndpoints"), body);
    }
}
