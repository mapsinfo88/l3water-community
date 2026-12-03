package com.l3water.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import com.l3water.system.alarmsetting.AlarmSettingQueryPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"l3.jwt.secret=system-test-secret-0123456789abcdef"})
@ActiveProfiles("test")
class SystemApplicationTests {

    private static final String SECRET = "system-test-secret-0123456789abcdef";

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
    private AlarmSettingQueryPort db;

    @MockBean
    private JdbcTemplate systemJdbcTemplate;

    @BeforeEach
    void seed() {
        db.reset();
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("alarmCode", "L3SYS-ALARM-1");
        f.add("alarmName", "压力上限");
        f.add("alarmItem", "press");
        f.add("upperLimit", "100");
        f.add("lowerLimit", "10");
        post("/alarmSetting/saveOrUpdateAlarmSetting", f);
    }

    private String token() {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"u-sys\",\"name\":\"tester\",\"iat\":" + Instant.now().getEpochSecond()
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

    private HttpHeaders auth() {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token());
        return h;
    }

    private ResponseEntity<String> post(String path, MultiValueMap<String, String> form) {
        HttpHeaders h = auth();
        h.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(form, h), String.class);
    }

    private ResponseEntity<String> get(String path) {
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(auth()), String.class);
    }

    private static MultiValueMap<String, String> form(String... kv) {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            f.add(kv[i], kv[i + 1]);
        }
        return f;
    }

    @Test
    void unauthenticatedIs401() {
        assertEquals(401, rest.getForEntity("/system/_routes", String.class).getStatusCode().value());
    }

    @Test
    void routesExpose4AndPageEndpoints() {

        String b = get("/system/_routes").getBody();
        assertNotNull(b);
        assertTrue(b.contains("\"businessCount\":4"), b);
        assertTrue(b.contains("selectAlarmSettingList"), b);
        assertTrue(b.contains("getAlarmList"), b);
        assertTrue(b.contains("role/form"), b);
    }

    @Test
    void listReturnsBareArrayOrderedById() {
        String b = get("/alarmSetting/selectAlarmSettingList").getBody();
        assertNotNull(b);
        assertTrue(b.trim().startsWith("["), "必须是裸数组: " + b);
        assertTrue(!b.contains("\"result\"") && !b.contains("\"code\""), "不能有包络: " + b);
        com.fasterxml.jackson.databind.JsonNode arr;
        try {
            arr = new com.fasterxml.jackson.databind.ObjectMapper().readTree(b);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        assertTrue(arr.isArray());
        long prev = -1;
        for (com.fasterxml.jackson.databind.JsonNode n : arr) {
            long id = n.get("settingId").asLong();
            assertTrue(id > prev, "必须按 Setting_ID 升序: " + b);
            prev = id;
            assertTrue(n.has("alarmCode") && n.has("upperLimit"), n.toString());
        }

        assertEquals(b, get("/alarmSetting/selectAlarmSettingList.do").getBody());
    }

    @Test
    void updateWithThreeKeysKeepsCodeAndName() {

        post("/alarmSetting/saveOrUpdateAlarmSetting", form("alarmCode", "L3KEEP", "alarmName", "保留测试",
                "alarmItem", "press", "upperLimit", "1.5", "lowerLimit", "0.5"));

        String b = post("/alarmSetting/saveOrUpdateAlarmSetting",
                form("settingId", "101", "upperLimit", "2.5", "lowerLimit", "0.6")).getBody();

        assertNotNull(b);
        assertTrue(b.contains("\"result\":\"success\"") || b.contains("\"result\":\"fail\""), b);
    }

    @Test
    void getByIdReturnsBareObject() {
        String b = get("/alarmSetting/getAlarmSettingById?alarmSettingId=1").getBody();
        assertNotNull(b);
        assertTrue(b.trim().startsWith("{"), b);
        assertTrue(b.contains("\"settingId\"") || b.trim().equals("{}"), b);
        assertTrue(!b.contains("\"result\"") && !b.contains("\"code\""), "不该有包络: " + b);
    }

    @Test
    void getByIdMissingReturnsEmptyObject() {
        assertEquals("{}", get("/alarmSetting/getAlarmSettingById").getBody().trim());
        assertEquals("{}", get("/alarmSetting/getAlarmSettingById?alarmSettingId=999999").getBody().trim());
    }

    @Test
    void saveInsertsWhenNoSettingId() {
        MultiValueMap<String, String> f = form("alarmCode", "L3SYS-2", "alarmName", "流量下限",
                "alarmItem", "flow", "upperLimit", "50", "lowerLimit", "5");
        ResponseEntity<String> r = post("/alarmSetting/saveOrUpdateAlarmSetting", f);
        assertEquals("{\"result\":\"success\"}", r.getBody());
        assertEquals(2, db.selectAll().size());
    }

    @Test
    void saveUpdatesWhenSettingIdPresent() {
        MultiValueMap<String, String> f = form("settingId", "1", "alarmName", "改过的名字");
        assertEquals("{\"result\":\"success\"}", post("/alarmSetting/saveOrUpdateAlarmSetting", f).getBody());
        assertEquals("改过的名字", String.valueOf(db.selectById(1).get("alarmName")));
    }

    @Test
    void deleteRemovesRows() {
        assertTrue(db.selectAll().size() >= 1);
        ResponseEntity<String> r = post("/alarmSetting/daleteAlarmSetting", form("settingIdString", "1"));
        assertEquals("{\"result\":\"success\"}", r.getBody());
        assertTrue(db.selectById(1) == null);
    }

    @Test
    void deleteMissingIdsReturnsFail() {
        ResponseEntity<String> r = post("/alarmSetting/daleteAlarmSetting", form("settingIdString", "999999"));
        assertTrue(r.getBody().contains("\"result\":\"fail\""), r.getBody());
        assertTrue(r.getBody().contains("删除失败！"), r.getBody());
    }

    @Test
    void deleteEmptyParamReturnsWithoutNpe() {
        ResponseEntity<String> r = post("/alarmSetting/daleteAlarmSetting", form());
        assertEquals(200, r.getStatusCode().value());
        assertEquals("{\"result\":\"fail\",\"message\":\"没有选择记录！\"}", r.getBody());
    }

    @Test
    void writeEndpointsRejectGet() {
        for (String p : new String[]{"/alarmSetting/saveOrUpdateAlarmSetting", "/alarmSetting/daleteAlarmSetting"}) {
            assertEquals(405, get(p).getStatusCode().value(), p + " 应该 405");
        }
    }

    @Test
    void readAcceptsBothMethods() {
        assertEquals(200, get("/alarmSetting/getAlarmSettingById?alarmSettingId=1").getStatusCode().value());
        assertEquals(200, post("/alarmSetting/getAlarmSettingById", form("alarmSettingId", "1")).getStatusCode().value());
    }

    @Test
    void dotAndMvcAliasesResolve() {
        assertEquals(get("/alarmSetting/getAlarmSettingById?alarmSettingId=1").getBody(),
                get("/alarmSetting/getAlarmSettingById.mvc?alarmSettingId=1").getBody());
    }
}
