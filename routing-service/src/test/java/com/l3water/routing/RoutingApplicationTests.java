package com.l3water.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.mockito.Mockito;
import org.junit.jupiter.api.BeforeEach;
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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"l3.jwt.secret=integration-test-secret-0123456789abcdef"})
@ActiveProfiles("test")
class RoutingApplicationTests {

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

    private String body() {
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

    private HttpHeaders authHeaders() {
        HttpHeaders h = new HttpHeaders();
        h.set("Authorization", "Bearer " + body());
        return h;
    }

    private HttpHeaders formHeaders() {
        HttpHeaders h = authHeaders();
        h.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        return h;
    }

    private ResponseEntity<Map> get(String path) {
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(authHeaders()), Map.class);
    }

    private ResponseEntity<Map> post(String path, MultiValueMap<String, String> form) {
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(form, formHeaders()), Map.class);
    }

    private ResponseEntity<String> postText(String path, MultiValueMap<String, String> form) {
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(form, formHeaders()), String.class);
    }

    private ResponseEntity<List> postList(String path, MultiValueMap<String, String> form) {
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(form, formHeaders()), List.class);
    }

    @Test
    void rejectsRequestWithoutToken() {
        ResponseEntity<Map> r = rest.getForEntity(
                "/routing/getRoutingPlanDetailByPlanId.do?routingPlanId=P1", Map.class);
        assertEquals(401, r.getStatusCode().value(), "未登录必须 401");
        assertEquals(1, r.getBody().get("code"));
    }

    @Test
    void rejectsInvalidToken() {
        HttpHeaders h = new HttpHeaders();
        h.set("Authorization", "Bearer not-a-real-token");
        ResponseEntity<Map> r = rest.exchange(
                "/routing/getRoutingPlanDetailByPlanId.do?routingPlanId=P1",
                HttpMethod.GET, new HttpEntity<>(h), Map.class);
        assertEquals(401, r.getStatusCode().value(), "伪 token 必须 401");
    }

    @Test
    void corsPreflightIsNotGuarded() {
        HttpHeaders h = new HttpHeaders();
        h.setOrigin("http://localhost:5273");
        h.setAccessControlRequestMethod(HttpMethod.POST);
        ResponseEntity<String> r = rest.exchange("/routing/getUserListByDeptId.do", HttpMethod.OPTIONS,
                new HttpEntity<>(h), String.class);
        assertFalse(r.getStatusCode().is5xxServerError(), "预检不应因鉴权失败而报错");
    }

    @Test
    void actuatorHealthIsNotGuarded() {
        ResponseEntity<String> r = rest.getForEntity("/actuator/health", String.class);
        assertEquals(200, r.getStatusCode().value());
        assertTrue(r.getBody().contains("UP"));
    }

    @Test
    void routingPlanDetailReturnsBareObject() {
        ResponseEntity<Map> r = rest.exchange("/routing/getRoutingPlanDetailByPlanId.do?routingPlanId=P1",
                HttpMethod.GET, new HttpEntity<>(authHeaders()), Map.class);
        assertNotNull(r.getBody());
        assertEquals("P1", r.getBody().get("routingPlanId"));
        assertTrue(r.getBody().containsKey("routingMan"), "wire 键是 RoutingPlan 驼峰");
        assertTrue(r.getBody().containsKey("routingArea"));
        assertFalse(r.getBody().containsKey("code"), "裸对象，不是 {code,data} 包络");
    }

    @Test
    void updateRoutingPlanReturnsPlainText() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("routingPlanId", "P1");
        form.add("routingArea", "杨庄");
        ResponseEntity<String> r = postText("/routing/go2UpdateRoutingPlan.do", form);
        assertEquals(200, r.getStatusCode().value());
        assertEquals("修改成功", r.getBody(), "老 wire 是纯文本，不是 JSON");

        MultiValueMap<String, String> empty = new LinkedMultiValueMap<>();
        assertEquals("修改失败", postText("/routing/go2UpdateRoutingPlan.do", empty).getBody(),
                "缺 routingPlanId 走老语义的失败文本");
    }

    @Test
    void userListEndpointsReturnBareArrayWithIdAndRealName() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("deptId", "D1");
        ResponseEntity<List> r1 = postList("/routing/getUserListByDeptId.do", form);
        assertTrue(r1.getBody().get(0) instanceof Map);
        assertTrue(((Map<?, ?>) r1.getBody().get(0)).containsKey("id"));
        assertTrue(((Map<?, ?>) r1.getBody().get(0)).containsKey("realName"));

        form = new LinkedMultiValueMap<>();
        form.add("groupId", "G1");
        ResponseEntity<List> r2 = postList("/routing/getRoutingManGroupMemberByGroupId.do", form);
        assertFalse(r2.getBody().isEmpty());

        ResponseEntity<List> r3 = postList("/routing/getRoutingMans.do", new LinkedMultiValueMap<>());
        assertFalse(r3.getBody().isEmpty());
        assertTrue(((Map<?, ?>) r3.getBody().get(0)).containsKey("userName"));
    }

    @Test
    void judgmentEndpointsReturnPlainTextOneOrMinusOne() {
        MultiValueMap<String, String> ok = new LinkedMultiValueMap<>();
        ok.add("taskId", "ok-1");
        assertEquals("1", postText("/routing/getJudgmentWorkFlowTaskId.do", ok).getBody().trim());

        MultiValueMap<String, String> bad = new LinkedMultiValueMap<>();
        bad.add("taskId", "missing");
        assertEquals("-1", postText("/routing/getJudgmentWorkFlowTaskId.do", bad).getBody().trim());

        MultiValueMap<String, String> batch = new LinkedMultiValueMap<>();
        batch.add("taskIdsStr", "ok-1,ok-2");
        assertEquals("1", postText("/routing/getBatchJudgmentWorkFlowTaskId.do", batch).getBody().trim());

        batch = new LinkedMultiValueMap<>();
        batch.add("taskIdsStr", "ok-1,missing");
        assertEquals("-1", postText("/routing/getBatchJudgmentWorkFlowTaskId.do", batch).getBody().trim(),
                "老系统遇缺即短路");
    }

    @Test
    void trajectoryEndpointsReturnBareArray() {
        ResponseEntity<List> latest = postList("/routing/getRoutingMansXy.do", new LinkedMultiValueMap<>());
        assertEquals(200, latest.getStatusCode().value());
        assertFalse(latest.getBody().isEmpty());
        assertTrue(((Map<?, ?>) latest.getBody().get(0)).containsKey("ACCOUNT"), "照 RoutingXy resultMap 列名");

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("userName", "zhangsan");
        form.add("date_start", "2016-08-01");
        form.add("date_end", "2016-08-31");
        ResponseEntity<List> hist = postList("/routing/getRoutingHistXy.do", form);
        assertFalse(hist.getBody().isEmpty());
    }

    @Test
    void saveRoutingXysWritesAndSignInWrites() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("routingXys_Json",
                "[{\"name\":\"张三\",\"x\":\"100.0\",\"y\":\"200.0\",\"account\":\"zhangsan\",\"taskId\":\"t1\"}]");
        ResponseEntity<Map> r = post("/routing/saveRoutingXys.do", form);
        assertEquals("success", r.getBody().get("result"));
        assertEquals("保存成功", r.getBody().get("message"));

        MultiValueMap<String, String> empty = new LinkedMultiValueMap<>();
        empty.add("routingXys_Json", "[]");
        assertEquals("fail", post("/routing/saveRoutingXys.do", empty).getBody().get("result"));

        MultiValueMap<String, String> sign = new LinkedMultiValueMap<>();
        sign.add("routingPlanID", "P1");
        sign.add("mapScope_Json", "{\"polyline\":[]}");
        ResponseEntity<Map> r2 = post("/routing/signIn_routing.do", sign);
        assertEquals("success", r2.getBody().get("result"));
        assertEquals("签到成功", r2.getBody().get("message"));

        MultiValueMap<String, String> bad = new LinkedMultiValueMap<>();
        bad.add("routingPlanID", "P1");
        assertEquals("fail", post("/routing/signIn_routing.do", bad).getBody().get("result"),
                "缺 mapScope_Json 必须失败");
    }

    @Test
    void mobileTaskSubmitStartAndFinishAllWrite() {

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("operating", "submit");
        form.add("routingTask_Json",
                "{\"routingTaskId\":\"T9\",\"routingPlanId\":\"P1\",\"finishRatie\":\"80%\",\"notFinishRatie\":\"20%\"}");
        ResponseEntity<Map> r = post("/routing/updateAppRoutingTaskById.do", form);
        assertEquals("success", r.getBody().get("result"), "submit 分支真写");
        assertEquals("保存成功", r.getBody().get("message"));

        form = new LinkedMultiValueMap<>();
        form.add("operating", "start");
        form.add("routingTask_Json", "{\"routingTaskId\":\"T9\"}");
        assertEquals("success", post("/routing/updateAppRoutingTaskById.do", form).getBody().get("result"));

        form = new LinkedMultiValueMap<>();
        form.add("operating", "finish");
        form.add("routingTask_Json", "{\"routingTaskId\":\"T9\",\"routingPlanId\":\"P1\"}");
        ResponseEntity<Map> r2 = post("/routing/updateAppRoutingTaskById.do", form);
        assertEquals("success", r2.getBody().get("result"), "finish 分支已真写");
        assertEquals("保存成功", r2.getBody().get("message"));
        assertFalse(String.valueOf(r2.getBody().get("message")).contains("流程引擎未接入"));

        ResponseEntity<Map> r3 = post("/routing/updateAppRoutingTaskById.do", new LinkedMultiValueMap<>());
        assertEquals("fail", r3.getBody().get("result"));
        assertTrue(String.valueOf(r3.getBody().get("message")).contains("传入操作类型失败"));

        form = new LinkedMultiValueMap<>();
        form.add("operating", "nope");
        form.add("routingTask_Json", "{\"routingTaskId\":\"T9\"}");
        ResponseEntity<Map> r4 = post("/routing/updateAppRoutingTaskById.do", form);
        assertEquals("fail", r4.getBody().get("result"));
        assertTrue(String.valueOf(r4.getBody().get("message")).contains("传入操作类型失败"));
    }

    @Test
    void flowEndpointsAreWiredToBpmAdapter() {

        String jsonItems = "[{\"routingPlanId\":\"P-1\",\"taskId\":\"T-1\"}]";
        String jsonAssign = "[{\"routingTaskId\":\"TK-1\",\"routingPlanId\":\"P-1\",\"taskId\":\"T-1\"}]";

        String[][] cases = {
                {"/routing/go2AddRoutingPlan.do", "routingPlanId", "P-1", null, null},
                {"/routing/go2SubmitRoutingPlan.do", "routingPlanIdTaskIdJson", jsonItems, null, null},
                {"/routing/go2deleteRoutingPlan.do", "routingPlanIdTaskIdJson", jsonItems, null, null},
                {"/routing/go2generateRoutingTask.do", "routingPlanId", "P-1", "taskId", "T-1"},
                {"/routing/go2ApprovalRoutingPlan.do", "routingPlanIdTaskIdJson", jsonItems, "isSubmit", "3"},
                {"/routing/go2RoutingTaskAssign.do", "routingTaskIdAssignJson", jsonAssign, "routingMan", "u1"},
                {"/routing/getMobileTasks_xj.do", "userStr", "zhangsan", null, null},
        };
        for (String[] p : cases) {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add(p[1], p[2]);
            if (p[3] != null) {
                form.add(p[3], p[4]);
            }
            ResponseEntity<Map> r = post(p[0], form);
            assertEquals(200, r.getStatusCode().value(), p[0] + " 业务失败仍是 200");
            assertEquals("fail", r.getBody().get("result"), p[0] + " 未起 8186 时必须 fail");
            String msg = String.valueOf(r.getBody().get("message"));
            assertTrue(msg.contains("bpm-adapter"), p[0] + " 的失败必须来自 bpm-adapter 调用");
            assertFalse(msg.contains("流程引擎未接入"), p[0] + " 不得再是挂起形态");
        }
    }

    @Test
    void generateRoutingTaskRejectsUnsupportedTypeInsteadOfFakeSuccess() {

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("routingPlanId", "BAD_TYPE");
        form.add("taskId", "T-1");
        ResponseEntity<Map> r = post("/routing/go2generateRoutingTask.do", form);
        assertEquals(200, r.getStatusCode().value());
        assertEquals("fail", r.getBody().get("result"));
        String msg = String.valueOf(r.getBody().get("message"));
        assertTrue(msg.contains("巡检类型不支持生成任务单"), msg);
        assertTrue(msg.contains("R_9"), "失败信息必须带上具体类型，否则用户不知道错在哪：" + msg);
        assertFalse(msg.contains("bpm-adapter"), "必须在碰流程之前失败（ fail 先于 bpm）：" + msg);
    }

    @Test
    void generateRoutingTaskRejectsAlreadyGeneratedPlan() {

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("routingPlanId", "GENERATED");
        form.add("taskId", "T-1");
        ResponseEntity<Map> r = post("/routing/go2generateRoutingTask.do", form);
        assertEquals(200, r.getStatusCode().value());
        assertEquals("fail", r.getBody().get("result"));
        String msg = String.valueOf(r.getBody().get("message"));
        assertTrue(msg.contains("已生成任务单"), msg);
        assertFalse(msg.contains("bpm-adapter"), "必须在碰流程之前失败：" + msg);
    }

    @Test
    void routingPlansReturnsPageEnvelopeWithFullTableSummary() {
        ResponseEntity<Map> r = get("/routing/plans.do?pageNo=1&pageSize=20");
        assertEquals(200, r.getStatusCode().value(), "列表失败也是 200 + code=1");
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> data = (Map<?, ?>) r.getBody().get("data");
        assertTrue(data.containsKey("dataList"));

        Map<?, ?> summary = (Map<?, ?>) data.get("summary");
        assertEquals(1L, ((Number) summary.get("total")).longValue());
        assertEquals(1L, ((Number) summary.get("pending")).longValue());

        Map<?, ?> row = (Map<?, ?>) ((List<?>) data.get("dataList")).get(0);
        assertEquals("pending", row.get("status"), "status 由 Is_Submit=2 派生");
        assertNotNull(row.get("flowTaskId"), "H3：列表必须带流程 taskId");
        assertTrue(row.containsKey("taskCount") && row.containsKey("taskDoneCount"),
                "任务进展从 routingtask 聚合，不改变计划状态");
        assertEquals("R_3", row.get("routingType"));
    }

    @Test
    void routingPlanTimelineMarksPendingNodeWithNullEndTime() {
        ResponseEntity<Map> r = get("/routing/plans/rp1/timeline.do");
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> data = (Map<?, ?>) r.getBody().get("data");
        assertEquals("rp1", data.get("routingPlanId"));
        assertEquals("PI-1", data.get("processId"));
        Map<?, ?> node = (Map<?, ?>) ((List<?>) data.get("nodes")).get(0);
        assertEquals("task-1", node.get("nodeId"));
        assertTrue(node.containsKey("endTime"));
        assertEquals(null, node.get("endTime"), "endTime=null 即当前待办，前端靠它取 taskId");
    }

    @Test
    void routingTasksReturnsDictionaryStatusTextAndNullTimesPreserved() {
        ResponseEntity<Map> r = get("/routing/tasks.do?pageNo=1&pageSize=20");
        assertEquals(200, r.getStatusCode().value(), "列表失败也是 200 + code=1");
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> data = (Map<?, ?>) r.getBody().get("data");
        assertTrue(data.containsKey("dataList"));

        Map<?, ?> summary = (Map<?, ?>) data.get("summary");
        assertEquals(2L, ((Number) summary.get("total")).longValue());
        assertEquals(2L, ((Number) summary.get("unassigned")).longValue(),
                "summary 键是语义名，不是字典码本身");
        assertTrue(summary.containsKey("notStarted") && summary.containsKey("unfinished"),
                "8 个字典码的键必须齐全，缺一个前端就少一个胶囊");

        Map<?, ?> row = (Map<?, ?>) ((List<?>) data.get("dataList")).get(0);
        assertEquals("0", row.get("taskStatus"), "任务侧状态是字典码，不是派生状态");
        assertEquals("未分配", row.get("taskStatusText"), "中文由 TASKSTATUS 字典映射，不硬编码");
        assertTrue(row.containsKey("taskEndTime"));
        assertEquals(null, row.get("taskEndTime"), "未结单就是没有结束时间，必须保留 null");
        assertNotNull(row.get("flowTaskId"), "派工入参要 taskId，列表直接带上");
    }

    @Test
    void routingPlanTasksReturnsUnpagedListForDrawerTab() {
        ResponseEntity<Map> r = get("/routing/plans/rp1/tasks.do");
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> data = (Map<?, ?>) r.getBody().get("data");
        assertEquals("rp1", data.get("routingPlanId"));

        assertFalse(data.containsKey("total"), "计划下任务单不分页，不应出现分页码");
        List<?> rows = (List<?>) data.get("dataList");
        assertEquals(2, rows.size());
        assertEquals("rp1", ((Map<?, ?>) rows.get(0)).get("routingPlanId"));
    }

    @Test
    void planCreateFormNormalizesLegacyStringKeys() {

        Map<String, String> form = new java.util.HashMap<>();
        form.put("routingMan", "吴立新");
        form.put("routingType", "R_3");
        form.put("planBeginTimeString", "2026-11-05");
        form.put("planEndTimeString", "2026-11-08");
        form.put("planCreateTimeString", "2026-11-04");
        Map<String, Object> plan =
                com.l3water.routing.web.RoutingController.normalizePlanCreateForm(form);
        assertEquals("2026-11-05", plan.get("planBeginTime"), "String 变体优先");
        assertEquals("2026-11-08", plan.get("planEndTime"), "String 变体优先");
        assertEquals("2026-11-04", plan.get("planCreateTime"), "计划安排时间不再被 now() 吞掉");
        assertEquals("吴立新", plan.get("routingMan"), "其余键原样透传");

        Map<String, String> bare = new java.util.HashMap<>();
        bare.put("planBeginTime", "2026-11-05 08:00:00");
        Map<String, Object> plan2 =
                com.l3water.routing.web.RoutingController.normalizePlanCreateForm(bare);
        assertEquals("2026-11-05 08:00:00", plan2.get("planBeginTime"), "裸键回落保留");
        assertTrue(plan2.get("planCreateTime") == null,
                "没给计划安排时间就不造键（持久层缺省 now()）");

        Map<String, String> blank = new java.util.HashMap<>();
        blank.put("planBeginTimeString", " ");
        blank.put("planBeginTime", "2026-11-06");
        Map<String, Object> plan3 =
                com.l3water.routing.web.RoutingController.normalizePlanCreateForm(blank);
        assertEquals("2026-11-06", plan3.get("planBeginTime"), "空白 String 变体回落裸键");
    }

    @Test
    void routeRegistryMatchesPublishedCapabilities() {
        ResponseEntity<Map> r = get("/routing/_routes.do");
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> data = (Map<?, ?>) r.getBody().get("data");

        assertEquals(26, ((Number) data.get("routeCount")).intValue(),
                "26 条消费能力（原 22 含 his-track + R1 两条 + R3 两条）");
        assertNotNull(data.get("routes"));
    }
}
