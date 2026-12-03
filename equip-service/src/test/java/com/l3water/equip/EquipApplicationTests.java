package com.l3water.equip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import com.l3water.security.authz.WriteAuthorizer;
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
class EquipApplicationTests {

    private static final String SECRET = "integration-test-secret-0123456789abcdef";

    @Autowired
    private TestRestTemplate rest;

    @MockBean
    private WriteAuthorizer writeAuthorizer;

    @org.junit.jupiter.api.BeforeEach
    void allowWritesInTest() {
        WriteAuthorizer.Decision allow = Mockito.mock(WriteAuthorizer.Decision.class);
        Mockito.when(allow.allowed()).thenReturn(true);
        Mockito.when(writeAuthorizer.check(Mockito.anyString(), Mockito.anyString(),
                Mockito.any())).thenReturn(allow);
    }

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

    @Test
    void rejectsRequestWithoutToken() {
        ResponseEntity<Map> r = rest.getForEntity("/equip/equipstate.do?equiptime=2026-10&username=x", Map.class);
        assertEquals(401, r.getStatusCode().value(), "未登录必须 401");
        assertEquals(1, r.getBody().get("code"));
    }

    @Test
    void rejectsInvalidToken() {
        HttpHeaders h = new HttpHeaders();
        h.set("Authorization", "Bearer not-a-real-token");
        ResponseEntity<Map> r = rest.exchange("/equip/equipstate.do?equiptime=2026-10&username=x",
                HttpMethod.GET, new HttpEntity<>(h), Map.class);
        assertEquals(401, r.getStatusCode().value(), "伪 token 必须 401");
    }

    @Test
    void corsPreflightIsNotGuarded() {
        HttpHeaders h = new HttpHeaders();
        h.setOrigin("http://localhost:5273");
        h.setAccessControlRequestMethod(HttpMethod.POST);
        ResponseEntity<String> r = rest.exchange("/equip/getUserListByDeptId.do", HttpMethod.OPTIONS,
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
    void equipstateReturnsBareArray() {

        ResponseEntity<List> r = rest.exchange("/equip/equipstate.do?equiptime=2026-10&username=zhangsan",
                HttpMethod.GET, new HttpEntity<>(authHeaders()), List.class);
        assertEquals(200, r.getStatusCode().value());
        assertNotNull(r.getBody());
        assertFalse(r.getBody().isEmpty(), "裸数组应有数据");
        assertTrue(r.getBody().get(0) instanceof Map, "元素应是对象");
        assertTrue(((Map<?, ?>) r.getBody().get(0)).containsKey("LineObjID"), "字段照 EqStatus resultMap");
    }

    @Test
    void equipPlanDetailReturnsBareObject() {
        ResponseEntity<Map> r = rest.exchange("/equip/getEquipPlanDetailByEquipPlanId.do?equipPlanId=P1",
                HttpMethod.GET, new HttpEntity<>(authHeaders()), Map.class);
        assertNotNull(r.getBody());
        assertEquals("P1", r.getBody().get("equipPlanId"));
    }

    @Test
    void updateEquipPlanReturnsPlainText() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("equipPlanId", "P1");
        form.add("equipTarget", "主干线");
        ResponseEntity<String> r = postText("/equip/go2UpdateEquipPlan.do", form);
        assertEquals(200, r.getStatusCode().value());
        assertEquals("修改成功", r.getBody(), "老 wire 是纯文本，不是 JSON");
    }

    @Test
    void userListEndpointsReturnBareArrayWithIdAndRealName() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("deptId", "D1");
        ResponseEntity<List> r1 = rest.exchange("/equip/getUserListByDeptId.do", HttpMethod.POST,
                new HttpEntity<>(form, formHeaders()), List.class);
        assertTrue(r1.getBody().get(0) instanceof Map);
        assertTrue(((Map<?, ?>) r1.getBody().get(0)).containsKey("id"));
        assertTrue(((Map<?, ?>) r1.getBody().get(0)).containsKey("realName"));

        form = new LinkedMultiValueMap<>();
        form.add("groupId", "G1");
        ResponseEntity<List> r2 = rest.exchange("/equip/getEquipManGroupMemberByGroupId.do", HttpMethod.POST,
                new HttpEntity<>(form, formHeaders()), List.class);
        assertFalse(r2.getBody().isEmpty());
    }

    @Test
    void judgmentEndpointsReturnPlainTextOneOrMinusOne() {
        MultiValueMap<String, String> ok = new LinkedMultiValueMap<>();
        ok.add("taskId", "ok-1");
        assertEquals("1", postText("/equip/getJudgmentWorkFlowTaskId.do", ok).getBody().trim());

        MultiValueMap<String, String> bad = new LinkedMultiValueMap<>();
        bad.add("taskId", "missing");
        assertEquals("-1", postText("/equip/getJudgmentWorkFlowTaskId.do", bad).getBody().trim());

        MultiValueMap<String, String> batch = new LinkedMultiValueMap<>();
        batch.add("taskIdsStr", "ok-1,ok-2");
        assertEquals("1", postText("/equip/getBatchJudgmentWorkFlowTaskId.do", batch).getBody().trim());

        batch = new LinkedMultiValueMap<>();
        batch.add("taskIdsStr", "ok-1,missing");
        assertEquals("-1", postText("/equip/getBatchJudgmentWorkFlowTaskId.do", batch).getBody().trim(),
                "老系统遇缺即短路");
    }

    @Test
    void mobileTaskSubmitWritesAndFinishIsSuspended() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("operating", "submit");
        form.add("equipTaskId", "T9");
        form.add("equipPlanId", "P1");
        form.add("taskId", "ok-1");
        form.add("taskStatus", "3");
        form.add("finishRatie", "80%");
        ResponseEntity<Map> r = post("/equip/go2EquipMobileTask.do", form);
        assertEquals("success", r.getBody().get("result"), "submit 分支真写");
        assertEquals("提交测漏任务信息成功！", r.getBody().get("message"));

        form = new LinkedMultiValueMap<>();
        form.add("operating", "finish");
        form.add("equipTaskId", "T9");
        form.add("equipPlanId", "P1");
        form.add("taskId", "ok-1");
        form.add("taskStatus", "4");
        ResponseEntity<Map> r2 = post("/equip/go2EquipMobileTask.do", form);
        assertEquals("success", r2.getBody().get("result"));
        assertEquals("完成设施维护任务信息成功！", r2.getBody().get("message"));

        ResponseEntity<Map> r3 = post("/equip/go2EquipMobileTask.do", new LinkedMultiValueMap<>());
        assertEquals("fail", r3.getBody().get("result"));
        assertTrue(String.valueOf(r3.getBody().get("message")).contains("传入参数错误"));
    }

    @Test
    void sixFlowEndpointsAreWiredToBpmAdapter() {

        String jsonItems = "[{\"equipPlanId\":\"P-1\",\"taskId\":\"T-1\"}]";
        String jsonAllot = "[{\"equipPlanId\":\"P-1\",\"equipTaskId\":\"TK-1\",\"taskId\":\"T-1\"}]";

        String[][] pend = {
                {"/equip/go2AddEquipPlan.do", "equipPlanId", "P-1", null, null},
                {"/equip/go2SubmitEquipPlan.do", "equipPlanIdTaskIdJson", jsonItems, null, null},
                {"/equip/go2deleteEquipPlan.do", "equipPlanIdTaskIdJson", jsonItems, null, null},
                {"/equip/go2generateEquipTask.do", "equipPlanId", "P-1", "taskId", "T-1"},
                {"/equip/go2ApprovalEquipPlan.do", "equipPlanIdTaskIdJson", jsonItems, "isSubmit", "3"},
                {"/equip/go2EquipTaskAllot.do", "equipPlanIdEquipTaskIdGzlTaskIdJson", jsonAllot,
                        "equipManId", "u1"},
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
    void routeRegistryMatchesThirteenCapabilities() {
        ResponseEntity<Map> r = get("/equip/_routes.do");
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> data = (Map<?, ?>) r.getBody().get("data");
        assertEquals(22, ((Number) data.get("routeCount")).intValue(),
                "22 条消费能力：原 14 条 + 0.8.0 补登的 4 条列表口与 1 条上报口 + 0.1.0-equip4 的 3 条（计划任务单/上报事件/导出）");
        assertNotNull(data.get("routes"));
    }

    @Test
    void equipCreateFormNormalizesLegacyStringKeys() {

        Map<String, String> legacy = Map.of(
                "planMan", "李四",
                "planBeginTimeString", "2026-11-05",
                "planEndTimeString", "2026-11-30");
        Map<String, Object> plan = com.l3water.equip.web.EquipController.normalizeEquipCreateForm(legacy);
        assertEquals("2026-11-05", plan.get("planBeginTime"), "String 变体归一为裸键");
        assertEquals("2026-11-30", plan.get("planEndTime"), "String 变体归一为裸键");
        assertEquals("李四", plan.get("planMan"), "其余键原样保留");

        Map<String, String> bare = Map.of("planBeginTime", "2026-11-05 08:00:00");
        Map<String, Object> plan2 = com.l3water.equip.web.EquipController.normalizeEquipCreateForm(bare);
        assertEquals("2026-11-05 08:00:00", plan2.get("planBeginTime"), "裸键回落保留");
    }

    @Test
    @SuppressWarnings("unchecked")
    void equipReportServesPagedEnvelope() {

        ResponseEntity<Map> r = get("/equip/report.mvc?pageNo=1&pageSize=20");
        assertEquals(200, r.getStatusCode().value(), "上报口必须 200");
        Map<String, Object> body = r.getBody();
        assertEquals(0, body.get("code"), "成功包络 code=0");
        Map<String, Object> data = (Map<String, Object>) body.get("data");
        assertNotNull(data, "data 容器必须在");
        assertEquals(1, data.get("pageNo"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("dataList");
        assertFalse(rows.isEmpty(), "test profile 有夹具行");
        Map<String, Object> first = rows.get(0);
        assertNotNull(first.get("realName"), "人员列必须有（老页出 0001 字面量的缺陷不复现）");
        assertNotNull(first.get("deptName"), "组名走真列，不许硬编码「闸门班」");
        assertTrue(first.get("deptName") instanceof String, "组名是字符串");
        assertNotNull(first.get("planFinishRate"), "完成率的 wire 键按契约是 planFinishRate（老代码 bgzqrjhwcl 不复现）");
        assertNotNull(first.get("lines"), "线路明细随行走");
    }

    @Test
    @SuppressWarnings("unchecked")
    void routesListIncludesReportAndFourListEndpoints() {

        Map<String, Object> data = get("/equip/_routes.mvc").getBody();
        List<Map<String, Object>> routes = (List<Map<String, Object>>) ((Map<String, Object>) data.get("data"))
                .get("routes");
        List<String> paths = routes.stream().map(m -> String.valueOf(m.get("path"))).toList();
        for (String p : List.of("/equip/plan/list.do", "/equip/approve/list.do", "/equip/task/list.do",
                "/equip/groups.do", "/equip/report.do", "/equip/plans/{id}/tasks.do",
                "/equip/report/events.do", "/equip/report/export.do")) {
            assertTrue(paths.contains(p), p + " 未登记进 _routes");
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void threeListsReturnRowsWithoutAnyBpmTodo() {

        for (String path : List.of("/equip/plan/list.mvc", "/equip/approve/list.mvc", "/equip/task/list.mvc")) {
            Map<String, Object> body = get(path).getBody();
            assertEquals(0, body.get("code"), path + " 无待办也必须 code=0");
            Map<String, Object> data = (Map<String, Object>) body.get("data");
            assertFalse(((List<Map<String, Object>>) data.get("dataList")).isEmpty(),
                    path + " 不得再被待办门禁清空");

            assertEquals(10, ((Number) data.get("pageSize")).intValue(), path + " 默认一页 10 条");
        }

        Map<String, Object> plan = firstRow("/equip/plan/list.mvc");
        assertEquals(2, plan.get("isSubmit"), "夹具行 isSubmit");
        assertEquals("task-flow-1", plan.get("flowTaskId"),
                "flowTaskId 由引擎任务表子查询按行回填，写动作要用它");
        assertTrue(plan.containsKey("mapScope"),
                "养护区域/线路列的点位来源 map_Scope 必须在（夹具行给 null，真库有值）");

        Map<String, Object> task = firstRow("/equip/task/list.mvc");
        assertNotNull(task.get("planDealCondition"), "完成情况列按老 JSP 取 equipplan.Deal_Condition");
        assertTrue(task.containsKey("finishRatie"),
                "完成率另给一列作证据：与 planDealCondition 并存，页面按老 JSP 用前者");
        assertEquals("未执行", task.get("taskStatus"));

        List<Map<String, Object>> groups = rest.exchange("/equip/groups.mvc", HttpMethod.GET,
                new HttpEntity<>(authHeaders()), List.class).getBody();
        assertFalse(groups.isEmpty(), "派工弹窗的班组下拉不能空");
    }

    @Test
    @SuppressWarnings("unchecked")
    void planTasksEndpointReturnsTaskRowsForOnePlan() {
        Map<String, Object> body = get("/equip/plans/plan-1/tasks.mvc").getBody();
        assertEquals(0, body.get("code"));
        Map<String, Object> data = (Map<String, Object>) body.get("data");
        assertEquals("plan-1", data.get("equipPlanId"), "回显计划 ID，前端据此对账批量条目");
        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("dataList");
        assertEquals("task-1", rows.get(0).get("equipTaskId"),
                "任务分配要拿 equiptask 主键，计划列表行里没有");
    }

    @Test
    @SuppressWarnings("unchecked")
    void reportEventsKeepsPlanLinkUnavailableInsteadOfFakingIt() {
        Map<String, Object> body = get("/equip/report/events.mvc?pageNo=1&pageSize=20").getBody();
        assertEquals(0, body.get("code"));
        Map<String, Object> data = (Map<String, Object>) body.get("data");
        Map<String, Object> event = ((List<Map<String, Object>>) data.get("dataList")).get(0);
        assertNotNull(event.get("eventTime"), "老页下半张表的三列都要在");
        assertTrue(event.containsKey("equipPlanId"), "字段必须留着，将来补上关联列不改前端");
        assertNull(event.get("equipPlanId"), "本机库没有 event→equipplan 关联列，恒 null 不伪造");
        assertEquals("unavailable", event.get("planLink"));
    }

    @Test
    void reportExportWritesXlsxWithEventsBlockAndCnFilename() throws Exception {
        ResponseEntity<byte[]> r = rest.exchange("/equip/report/export.mvc?planMonth=11",
                HttpMethod.GET, new HttpEntity<>(authHeaders()), byte[].class);
        assertEquals(200, r.getStatusCode().value());
        assertTrue(String.valueOf(r.getHeaders().getContentType())
                .contains("spreadsheetml.sheet"), "扩展名与 Content-Type 一并改成标准 xlsx（老链是 .xls）");
        String cd = String.valueOf(r.getHeaders().getFirst("Content-Disposition"));
        assertTrue(cd.contains("filename*=UTF-8''"), "中文文件名走 RFC 5987：" + cd);
        byte[] body = r.getBody();
        assertTrue(body.length > 200, "xlsx 不该是空壳");
        assertEquals((byte) 'P', body[0]);
        assertEquals((byte) 'K', body[1]);

        String sheet = null;
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(
                new java.io.ByteArrayInputStream(body))) {
            for (java.util.zip.ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if (e.getName().equals("xl/worksheets/sheet1.xml")) {
                    sheet = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        assertNotNull(sheet, "必须有 sheet1 部件");
        assertTrue(sheet.contains("设施维护线路"), "主表列头按 equip 域措辞（不是「测漏线路」）");
        assertTrue(sheet.contains("张三"), "主表数据行");
        assertTrue(sheet.contains("上报时间"),
                "老导出在同一张表下面还接了上报事件块，缺半张表等于骗用户");
        assertTrue(sheet.contains("井盖异响"), "事件数据行");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> firstRow(String path) {
        Map<String, Object> data = (Map<String, Object>) get(path).getBody().get("data");
        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("dataList");
        return rows.get(0);
    }
}
