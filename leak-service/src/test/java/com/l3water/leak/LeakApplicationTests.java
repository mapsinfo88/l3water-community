package com.l3water.leak;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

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
class LeakApplicationTests {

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

    private ResponseEntity<byte[]> getBytes(String path) {
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(authHeaders()), byte[].class);
    }

    private ResponseEntity<Map> post(String path, MultiValueMap<String, String> form) {
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(form, formHeaders()), Map.class);
    }

    private ResponseEntity<String> postText(String path, MultiValueMap<String, String> form) {
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(form, formHeaders()), String.class);
    }

    @Test
    void rejectsRequestWithoutToken() {
        ResponseEntity<Map> r = rest.getForEntity("/leak/leakstate.do?leaktime=2026-10&username=x", Map.class);
        assertEquals(401, r.getStatusCode().value(), "未登录必须 401");
        assertEquals(1, r.getBody().get("code"));
    }

    @Test
    void rejectsInvalidToken() {
        HttpHeaders h = new HttpHeaders();
        h.set("Authorization", "Bearer not-a-real-token");
        ResponseEntity<Map> r = rest.exchange("/leak/leakstate.do?leaktime=2026-10&username=x",
                HttpMethod.GET, new HttpEntity<>(h), Map.class);
        assertEquals(401, r.getStatusCode().value(), "伪 token 必须 401");
    }

    @Test
    void corsPreflightIsNotGuarded() {
        HttpHeaders h = new HttpHeaders();
        h.setOrigin("http://localhost:5273");
        h.setAccessControlRequestMethod(HttpMethod.POST);
        ResponseEntity<String> r = rest.exchange("/leak/getUserListByDeptId.do", HttpMethod.OPTIONS,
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
    void leakstateReturnsBareArray() {

        ResponseEntity<List> r = rest.exchange("/leak/leakstate.do?leaktime=2026-10&username=zhangsan",
                HttpMethod.GET, new HttpEntity<>(authHeaders()), List.class);
        assertEquals(200, r.getStatusCode().value());
        assertNotNull(r.getBody());
        assertFalse(r.getBody().isEmpty(), "裸数组应有数据");
        assertTrue(r.getBody().get(0) instanceof Map, "元素应是对象");
        assertTrue(((Map<?, ?>) r.getBody().get(0)).containsKey("LineObjID"), "字段照 CLStatus resultMap");
    }

    @Test
    void leakPlanDetailReturnsBareObject() {
        ResponseEntity<Map> r = rest.exchange("/leak/getLeakPlanDetailByLeakPlanId.do?leakPlanId=P1",
                HttpMethod.GET, new HttpEntity<>(authHeaders()), Map.class);
        assertNotNull(r.getBody());
        assertEquals("P1", r.getBody().get("leakPlanId"));
    }

    @Test
    void updateLeakPlanReturnsPlainText() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("leakPlanId", "P1");
        form.add("leakTarget", "主干线");
        ResponseEntity<String> r = postText("/leak/go2UpdateLeakPlan.do", form);
        assertEquals(200, r.getStatusCode().value());
        assertEquals("修改成功", r.getBody(), "老 wire 是纯文本，不是 JSON");
    }

    @Test
    void userListEndpointsReturnBareArrayWithIdAndRealName() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("deptId", "D1");
        ResponseEntity<List> r1 = rest.exchange("/leak/getUserListByDeptId.do", HttpMethod.POST,
                new HttpEntity<>(form, formHeaders()), List.class);
        assertTrue(r1.getBody().get(0) instanceof Map);
        assertTrue(((Map<?, ?>) r1.getBody().get(0)).containsKey("id"));
        assertTrue(((Map<?, ?>) r1.getBody().get(0)).containsKey("realName"));

        form = new LinkedMultiValueMap<>();
        form.add("groupId", "G1");
        ResponseEntity<List> r2 = rest.exchange("/leak/getLeakManGroupMemberByGroupId.do", HttpMethod.POST,
                new HttpEntity<>(form, formHeaders()), List.class);
        assertFalse(r2.getBody().isEmpty());
    }

    @Test
    void judgmentEndpointsReturnPlainTextOneOrMinusOne() {
        MultiValueMap<String, String> ok = new LinkedMultiValueMap<>();
        ok.add("taskId", "ok-1");
        assertEquals("1", postText("/leak/getJudgmentWorkFlowTaskId.do", ok).getBody().trim());

        MultiValueMap<String, String> bad = new LinkedMultiValueMap<>();
        bad.add("taskId", "missing");
        assertEquals("-1", postText("/leak/getJudgmentWorkFlowTaskId.do", bad).getBody().trim());

        MultiValueMap<String, String> batch = new LinkedMultiValueMap<>();
        batch.add("taskIdsStr", "ok-1,ok-2");
        assertEquals("1", postText("/leak/getBatchJudgmentWorkFlowTaskId.do", batch).getBody().trim());

        batch = new LinkedMultiValueMap<>();
        batch.add("taskIdsStr", "ok-1,missing");
        assertEquals("-1", postText("/leak/getBatchJudgmentWorkFlowTaskId.do", batch).getBody().trim(),
                "老系统遇缺即短路");
    }

    @Test
    void mobileTaskSubmitAndFinishBothWrite() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("operating", "submit");
        form.add("leakTaskId", "T9");
        form.add("leakPlanId", "P1");
        form.add("taskId", "ok-1");
        form.add("taskStatus", "3");
        form.add("finishRatie", "80%");
        ResponseEntity<Map> r = post("/leak/go2LeakMobileTask.do", form);
        assertEquals("success", r.getBody().get("result"), "submit 分支真写");
        assertEquals("提交测漏任务信息成功！", r.getBody().get("message"));

        form = new LinkedMultiValueMap<>();
        form.add("operating", "finish");
        form.add("leakTaskId", "T9");
        form.add("leakPlanId", "P1");
        form.add("taskId", "ok-1");
        form.add("taskStatus", "4");
        ResponseEntity<Map> r2 = post("/leak/go2LeakMobileTask.do", form);
        assertEquals("success", r2.getBody().get("result"), "finish 分支真写");
        assertEquals("完成测漏任务信息成功！", r2.getBody().get("message"));

        ResponseEntity<Map> r3 = post("/leak/go2LeakMobileTask.do", new LinkedMultiValueMap<>());
        assertEquals("fail", r3.getBody().get("result"));
        assertTrue(String.valueOf(r3.getBody().get("message")).contains("传入参数错误"));
    }

    @Test
    void sixFlowEndpointsAreWiredToBpmAdapter() {

        String jsonItems = "[{\"leakPlanId\":\"P-1\",\"taskId\":\"T-1\"}]";
        String jsonAllot = "[{\"leakPlanId\":\"P-1\",\"leakTaskId\":\"TK-1\",\"taskId\":\"T-1\"}]";

        String[][] pend = {
                {"/leak/go2AddLeakPlan.do", "leakPlanId", "P-1", null, null},
                {"/leak/go2SubmitLeakPlan.do", "leakPlanIdTaskIdJson", jsonItems, null, null},
                {"/leak/go2deleteLeakPlan.do", "leakPlanIdTaskIdJson", jsonItems, null, null},
                {"/leak/go2generateLeakTask.do", "leakPlanId", "P-1", "taskId", "T-1"},
                {"/leak/go2ApprovalLeakPlan.do", "leakPlanIdTaskIdJson", jsonItems, "isSubmit", "3"},
                {"/leak/go2LeakTaskAllot.do", "leakPlanIdleakTaskIdGzlTaskIdJson", jsonAllot, "leakManId", "u1"},
        };
        for (String[] p : pend) {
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
    void leakPlansReturnsPageEnvelope() {
        ResponseEntity<Map> r = get("/leak/plans?pageNo=1&pageSize=20");
        assertEquals(200, r.getStatusCode().value());
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> data = (Map<?, ?>) r.getBody().get("data");
        assertTrue(data.get("dataList") instanceof List, "dataList 必须是数组（不是裸对象）");
        List<?> rows = (List<?>) data.get("dataList");
        assertFalse(rows.isEmpty(), "InMemory 夹具应有 1 行计划");
        assertTrue(((Map<?, ?>) rows.get(0)).containsKey("leakPlanId"));
        assertTrue(((Map<?, ?>) rows.get(0)).containsKey("status"), "状态由后端派生，不新增库列");
        assertEquals(1, ((Number) data.get("pageNo")).intValue());
        assertEquals(1L, ((Number) data.get("total")).longValue());

        ResponseEntity<Map> filtered = get("/leak/plans?status=approved");
        Map<?, ?> filteredData = (Map<?, ?>) filtered.getBody().get("data");
        assertTrue(((List<?>) filteredData.get("dataList")).isEmpty(), "status 过滤应下推到查询");
        assertEquals(0L, ((Number) filteredData.get("total")).longValue());
    }

    @Test
    void leakPlanTimelineReturnsEnvelopeAndEmptyForUnknownPlan() {
        ResponseEntity<Map> r = get("/leak/plans/P1/timeline");
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> data = (Map<?, ?>) r.getBody().get("data");
        assertEquals("P1", data.get("leakPlanId"));
        assertEquals("PI-TEST-1", data.get("processId"));
        assertTrue(data.get("nodes") instanceof List);
        assertFalse(((List<?>) data.get("nodes")).isEmpty());

        ResponseEntity<Map> unknown = get("/leak/plans/NO_SUCH/timeline");
        assertEquals(0, unknown.getBody().get("code"), "未推流程/查无计划也回 200，不报 404");
        Map<?, ?> empty = (Map<?, ?>) unknown.getBody().get("data");
        assertEquals(null, empty.get("processId"));
        assertTrue(((List<?>) empty.get("nodes")).isEmpty());
    }

    @Test
    void leakPlanTasksReturnsEnvelopeAndEmptyForUnknownPlan() {
        ResponseEntity<Map> r = get("/leak/plans/P1/tasks");
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> data = (Map<?, ?>) r.getBody().get("data");
        assertEquals("P1", data.get("leakPlanId"));
        assertTrue(data.get("dataList") instanceof List, "dataList 必须是数组（不是裸对象）");
        List<?> rows = (List<?>) data.get("dataList");
        assertFalse(rows.isEmpty(), "InMemory 夹具应有 1 条任务单");
        Map<?, ?> row = (Map<?, ?>) rows.get(0);
        assertTrue(row.containsKey("leakTaskId"), "派工批量条目键要用它");
        assertEquals("已执行", row.get("taskStatus"), "Task_Status 原样返回字典中文值，不做枚举映射");

        ResponseEntity<Map> unknown = get("/leak/plans/NO_SUCH/tasks");
        assertEquals(0, unknown.getBody().get("code"), "计划查无任务单也回 200，不报 404");
        assertTrue(((List<?>) ((Map<?, ?>) unknown.getBody().get("data")).get("dataList")).isEmpty());
    }

    @Test
    void routeRegistryMatchesSeventeenCapabilities() {
        ResponseEntity<Map> r = get("/leak/_routes.do");
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> data = (Map<?, ?>) r.getBody().get("data");

        assertEquals(22, ((Number) data.get("routeCount")).intValue(),
                "22 条：verified 8（含 report）+ partial 1（mobileTask）+ bpm-adapter 6"
                        + " + L1/L2 只读 3 + L3 报表 2 + 任务管理 2");
        assertNotNull(data.get("routes"));
    }

    @Test
    void reportEventsReturnsPageEnvelopeAndStaysUnlinked() {
        ResponseEntity<Map> r = get("/leak/report/events.do?userId=u1&planMonth=7");
        assertEquals(200, r.getStatusCode().value());
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> data = (Map<?, ?>) r.getBody().get("data");
        assertNotNull(data.get("dataList"), "信封必须有 dataList");
        assertEquals(1, ((Number) data.get("pageNo")).intValue());
        List<?> list = (List<?>) data.get("dataList");
        assertFalse(list.isEmpty(), "u1 应有事件行");

        Map<?, ?> row = (Map<?, ?>) list.get(0);

        assertTrue(row.containsKey("leakPlanId"), "leakPlanId 必须是显式 null 的键，不能整个缺失");
        assertNull(row.get("leakPlanId"), "无关联列时 leakPlanId 必须为 null");
        assertEquals("unavailable", row.get("planLink"));
    }

    @Test
    void reportExportReturnsXlsxBinaryNotJson() {
        ResponseEntity<byte[]> r = getBytes("/leak/report/export.do?userId=u1&planMonth=7");
        assertEquals(200, r.getStatusCode().value());
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                r.getHeaders().getFirst("Content-Type"));
        String cd = String.valueOf(r.getHeaders().getFirst("Content-Disposition"));
        assertTrue(cd.contains("filename*=UTF-8''"), "中文文件名必须走 RFC 5987 的 filename*");
        assertTrue(cd.contains("attachment"), "必须声明 attachment 才会触发下载");

        byte[] body = r.getBody();
        assertNotNull(body);

        assertTrue(body.length > 4);
        assertEquals('P', (char) body[0]);
        assertEquals('K', (char) body[1]);
    }

    @Test
    void xlsxWriterProducesOpenableContainer() {
        List<Map<String, Object>> rows = List.of(
                com.l3water.leak.report.XlsxWriter.row(
                        "realName", "张三", "deptName", "测漏一班", "planMonth", 7,
                        "totalTasks", 8, "finishedTasks", 6, "unfinishedTasks", 2,
                        "planFinishRate", 75,
                        "lines", List.of(com.l3water.leak.report.XlsxWriter.row(
                                "lineName", "康乐路"))),

                com.l3water.leak.report.XlsxWriter.row("realName", null));
        byte[] body = com.l3water.leak.report.XlsxWriter.leakReport("测漏报表统计", rows);
        assertEquals('P', (char) body[0]);
        assertEquals('K', (char) body[1]);

        java.util.Set<String> parts = new java.util.HashSet<>();
        try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(
                new java.io.ByteArrayInputStream(body), java.nio.charset.StandardCharsets.UTF_8)) {
            java.util.zip.ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                parts.add(e.getName());
            }
        } catch (java.io.IOException io) {
            fail("xlsx 不是合法 ZIP：" + io.getMessage());
        }
        assertTrue(parts.contains("[Content_Types].xml"), "缺 [Content_Types].xml");
        assertTrue(parts.contains("_rels/.rels"), "缺 _rels/.rels");
        assertTrue(parts.contains("xl/workbook.xml"), "缺 xl/workbook.xml");
        assertTrue(parts.contains("xl/_rels/workbook.xml.rels"), "缺 workbook 关系");
        assertTrue(parts.contains("xl/worksheets/sheet1.xml"), "缺工作表部件");
    }

    @Test
    void leakCreateFormNormalizesLegacyStringKeys() {

        Map<String, String> legacy = Map.of(
                "planMan", "张三",
                "planBeginTimeString", "2026-11-05",
                "planEndTimeString", "2026-11-30");
        Map<String, Object> plan = com.l3water.leak.web.LeakController.normalizeLeakCreateForm(legacy);
        assertEquals("2026-11-05", plan.get("planBeginTime"), "String 变体归一为裸键");
        assertEquals("2026-11-30", plan.get("planEndTime"), "String 变体归一为裸键");
        assertEquals("张三", plan.get("planMan"), "其余键原样保留");

        Map<String, String> bare = Map.of("planBeginTime", "2026-11-05 08:00:00");
        Map<String, Object> plan2 = com.l3water.leak.web.LeakController.normalizeLeakCreateForm(bare);
        assertEquals("2026-11-05 08:00:00", plan2.get("planBeginTime"), "裸键回落保留");
    }
}
