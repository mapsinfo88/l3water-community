package com.l3water.monitor;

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
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"l3.jwt.secret=integration-test-secret-0123456789abcdef"})
@ActiveProfiles("test")
class MonitorApplicationTests {

    private static final String SECRET = "integration-test-secret-0123456789abcdef";

    private static final String[][] ROUTES = {
            {"/device/selectDevicesByLevel.do?levels=3", "list"},
            {"/device/selectSubDevidesByIds.do", "list"},
            {"/device/selectDevideByParentIdAndDeviceType.do?deviceType=水源井&parentcode=RT01", "list"},
            {"/area/selectAreas.do", "list"},
            {"/area/selectAreaByParentCodes.do", "list"},
            {"/areaRelate/selectAreaDeviceRelateByAreaId.do?areaId=A01", "list"},
            {"/monnitor/selectWaterCellByCode.do?code=SC001", "object"},
            {"/monnitor/selectAll.do", "list"},
            {"/monnitor/selectMonitorAll.do?paras=水厂,水源井&paras2=WC01,RT01/RT02", "object"},
            {"/monnitor/selectByDeviceTypeAndPrentCode.do?deviceType=水源井&parentCode=RT01", "list"},
            {"/monnitor/selectWorksByCode.do?code=WC01", "list"},
            {"/monnitor/selectPressPointByDeviceTypeAndPrentCode.do?deviceType=监测点&parentCode=RT01", "list"},
            {"/monnitor/selectPressPointByCode.do?code=PP001", "object"},
            {"/monnitor/selectAllPressPoints.do", "list"},
            {"/monnitor/selectAllWaterQuality.do", "list"},
            {"/monnitor/selectPupmByDeviceTypeAndPrentCode.do?deviceType=配水泵&parentCode=RT01", "list"},
            {"/monnitor/selectAddChlorineByDeviceTypeAndPrentCode.do?deviceType=加氯罐&parentCode=RT01", "list"},
            {"/monnitor/selectPressureStationByDeviceTypeAndPrentCode.do?deviceType=加压泵&parentCode=RT01", "list"},
            {"/monnitor/selectCompStationMonitorByCode.do?code=CS001", "list"},
            {"/monnitor/procedureUp_selectYunYing.do", "list"},
            {"/bigUser/selectBigUserMonitorByAreaID.do?areaId=A01", "list"},
            {"/bigUser/selectBigUserMonitorByBigUserID.do?bigUserID=M001", "list"},
    };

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

    @Test
    void rejectsRequestWithoutToken() {

        ResponseEntity<Map> r = get("/area/selectAreas.do", null, Map.class);
        assertEquals(401, r.getStatusCode().value(), "未登录必须 401");
        assertEquals(1, r.getBody().get("code"));
        assertNotNull(r.getBody().get("msg"));
    }

    @Test
    void rejectsInvalidToken() {
        ResponseEntity<Map> r = get("/area/selectAreas.do", "Bearer not-a-real-token", Map.class);
        assertEquals(401, r.getStatusCode().value(), "伪 token 必须 401");
        assertEquals(1, r.getBody().get("code"));
    }

    @Test
    void corsPreflightIsNotGuarded() {
        HttpHeaders h = new HttpHeaders();
        h.setOrigin("http://localhost:5173");
        h.setAccessControlRequestMethod(HttpMethod.GET);
        ResponseEntity<String> r = rest.exchange("/area/selectAreas.do", HttpMethod.OPTIONS,
                new HttpEntity<>(h), String.class);
        assertFalse(r.getStatusCode().is5xxServerError(),
                "预检不应因鉴权失败而报错；实际状态=" + r.getStatusCode());
    }

    @Test
    void actuatorHealthIsNotGuarded() {
        ResponseEntity<String> r = rest.getForEntity("/actuator/health", String.class);
        assertEquals(200, r.getStatusCode().value(), "健康检查必须免鉴权，否则探针全部失效");
        assertTrue(r.getBody().contains("UP"), "actuator health 应返回 UP");
    }

    @Test
    void allContractRoutesReturnSuccessEnvelope() {
        for (String[] route : ROUTES) {
            ResponseEntity<Map> r = get(route[0], bearer(), Map.class);
            assertEquals(0, r.getBody().get("code"), "路由 " + route[0] + " 应返回业务成功");
            Object data = r.getBody().get("data");
            assertNotNull(data, "路由 " + route[0] + " 的 data 不应为空");
            if ("list".equals(route[1])) {
                assertTrue(data instanceof List, "路由 " + route[0] + " 的 data 应是数组");
                assertFalse(((List<?>) data).isEmpty(), "路由 " + route[0] + " 样例实现应能取到数据");
            } else {
                assertTrue(data instanceof Map, "路由 " + route[0] + " 的 data 应是对象");
            }
        }
    }

    @Test
    void routeRegistryMatchesContractCount() {
        ResponseEntity<Map> r = get("/monitor/_routes", bearer(), Map.class);
        assertEquals(0, r.getBody().get("code"));
        List<?> routes = (List<?>) r.getBody().get("data");

        assertEquals(37, routes.size(), "路由清单数量应等于契约 verified 条数");
    }

    @Test
    void pressPointByCodeNotFoundIsEmptyStateNotError() {
        ResponseEntity<Map> r = get("/monnitor/selectPressPointByCode.do?code=", bearer(), Map.class);
        assertEquals(0, r.getBody().get("code"));
        assertNull(r.getBody().get("data"));
    }

    @Test
    void monitorAllRejectsMismatchedParams() {
        ResponseEntity<Map> r = get("/monnitor/selectMonitorAll.do?paras=水厂,水源井&paras2=WC01",
                bearer(), Map.class);
        assertEquals(1, r.getBody().get("code"));
        assertNotNull(r.getBody().get("msg"));
    }

    @Test
    void addChlorineReturnsExpectedFieldShape() {
        ResponseEntity<Map> r = get(
                "/monnitor/selectAddChlorineByDeviceTypeAndPrentCode.do?deviceType=加氯罐&parentCode=WC01",
                bearer(), Map.class);
        assertEquals(0, r.getBody().get("code"));
        List<?> data = (List<?>) r.getBody().get("data");
        assertFalse(data.isEmpty());
        Map<?, ?> first = (Map<?, ?>) data.get(0);

        assertTrue(first.containsKey("code"));
        assertTrue(first.containsKey("deviceName"));
        assertTrue(first.containsKey("pumpRunStatus"));
        assertTrue(first.containsKey("valveSwitchStatus"));
        assertTrue(first.containsKey("chlorineTankLevel"));
        assertTrue(first.containsKey("dosage"));
        assertTrue(first.containsKey("outChlorine"));
    }

    @Test
    void bigUserByUserIdIncludesValueDate() {
        ResponseEntity<Map> r = get("/bigUser/selectBigUserMonitorByBigUserID.do?bigUserID=M001",
                bearer(), Map.class);
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> first = (Map<?, ?>) ((List<?>) r.getBody().get("data")).get(0);
        assertTrue(first.containsKey("valueDate"), "按用户查比按区域查多一列 valueDate（Mapper 原文如此）");
    }

    @Test
    void selftestHonestlyReportsNoDatabase() {
        ResponseEntity<Map> r = get("/monitor/_selftest", bearer(), Map.class);
        assertEquals(0, r.getBody().get("code"));
        Map<?, ?> data = (Map<?, ?>) r.getBody().get("data");
        assertEquals(Boolean.FALSE, data.get("dbBacked"),
                "测试环境下必须诚实显示未接库，避免样例数据被误当真实数据");
    }

    private <T> ResponseEntity<T> get(String path, String authHeader, Class<T> type) {
        HttpHeaders h = new HttpHeaders();
        if (authHeader != null) {
            h.set(HttpHeaders.AUTHORIZATION, authHeader);
        }
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(h), type);
    }

    private static String bearer() {
        return "Bearer " + mint(SECRET, Instant.now().getEpochSecond() + 600);
    }

    private static String mint(String secret, long exp) {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"u1\",\"name\":\"tester\",\"iat\":" + Instant.now().getEpochSecond()
                        + ",\"exp\":" + exp + ",\"iss\":\"l3-auth-portal\",\"aud\":\"l3-services\"}").getBytes(StandardCharsets.UTF_8));
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String sig = Base64.getUrlEncoder().withoutPadding().encodeToString(
                    mac.doFinal((header + "." + payload).getBytes(StandardCharsets.US_ASCII)));
            return header + "." + payload + "." + sig;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
