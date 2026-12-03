package com.l3water.dispatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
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
class DispatchApplicationTests {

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

    private HttpHeaders authHeaders() {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token());
        return h;
    }

    private ResponseEntity<String> get(String path) {
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(authHeaders()), String.class);
    }

    private ResponseEntity<byte[]> getBytes(String path) {
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(authHeaders()), byte[].class);
    }

    private ResponseEntity<String> postForm(String path, MultiValueMap<String, String> form) {
        HttpHeaders h = authHeaders();
        h.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(form, h), String.class);
    }

    @Test
    void unauthenticatedIs401() {
        ResponseEntity<String> r = rest.getForEntity("/dispatchReport/report/users", String.class);
        assertEquals(401, r.getStatusCode().value());
    }

    @Test
    void reportUsersIsBareArray() {
        ResponseEntity<String> r = get("/dispatchReport/report/users");
        assertEquals(200, r.getStatusCode().value());
        assertTrue(r.getBody().trim().startsWith("["), "应该是裸数组: " + r.getBody());
        assertTrue(r.getBody().contains("\"REALNAME\""), "key 保持大写: " + r.getBody());
    }

    @Test
    void repairInfoIsBareObjectWithAliases() {
        ResponseEntity<String> r = get("/dispatchReport/report/repair/info"
                + "?startTime=2026-10-01&endTime=2026-10-31&userId=u1&userName=张三");
        assertEquals(200, r.getStatusCode().value());
        String b = r.getBody();
        assertTrue(b.trim().startsWith("{"), "应该是裸对象: " + b);
        assertTrue(b.contains("\"totalCount1\""), b);

        assertTrue(b.contains("\"reportUser\":\"张三\""), b);
        assertTrue(b.contains("reportDate"), b);
    }

    @Test
    void stopWaterInfoIsBareObject() {
        ResponseEntity<String> r = get("/dispatchReport/report/stopWater/info?startTime=2026-10-01&endTime=2026-10-31");
        assertEquals(200, r.getStatusCode().value());
        assertTrue(r.getBody().contains("\"totalCount1\""), r.getBody());
    }

    @Test
    void repairDownloadReturnsRealXls() {
        ResponseEntity<byte[]> r = getBytes("/dispatchReport/report/repair/download"
                + "?startTime=2026-10-01&endTime=2026-10-31&userId=u1");
        assertEquals(200, r.getStatusCode().value());
        byte[] body = r.getBody();
        assertNotNull(body);
        assertTrue(body.length > 1000, "xls 太小: " + (body == null ? -1 : body.length));

        assertEquals((byte) 0xD0, body[0]);
        assertEquals((byte) 0xCF, body[1]);
        assertEquals((byte) 0x11, body[2]);
        assertEquals((byte) 0xE0, body[3]);
        String cd = r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
        assertNotNull(cd);
        assertTrue(cd.contains("filename*=UTF-8''"), cd);
    }

    @Test
    void stopWaterDownloadReturnsRealXls() {
        ResponseEntity<byte[]> r = getBytes("/dispatchReport/report/stopWater/download"
                + "?startTime=2026-10-01&endTime=2026-10-31&userId=u1");
        assertEquals(200, r.getStatusCode().value());
        assertEquals((byte) 0xD0, r.getBody()[0]);
        assertEquals((byte) 0xCF, r.getBody()[1]);
    }

    @Test
    void doRegEventIsPlainText() {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("eventIdString", "E1,E2");
        ResponseEntity<String> r = postForm("/event/doRegEvent", f);
        assertEquals(200, r.getStatusCode().value());
        assertEquals("success", r.getBody());
    }

    @Test
    void doNotRegEventIsPlainText() {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("eventIdString", "E1");
        assertEquals("success", postForm("/event/doNotRegEvent", f).getBody());
    }

    @Test
    void locationEventAddrEnvelope() {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("eventId", "E1");
        f.add("x", "485297.78");
        f.add("y", "307306.56");
        assertEquals("{\"result\":\"success\"}", postForm("/event/locationEventAddr", f).getBody());

        MultiValueMap<String, String> bad = new LinkedMultiValueMap<>();
        bad.add("eventId", "E1");
        String body = postForm("/event/locationEventAddr", bad).getBody();
        assertTrue(body.contains("\"result\":\"fail\""), body);
        assertTrue(body.contains("参数有误"), body);
    }

    @Test
    void reportEventRequiresFileNames() {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("eventDes", "井盖破损");
        f.add("userId", "u1");
        String body = postForm("/event/reportEvent", f).getBody();
        assertTrue(body.contains("\"result\":\"fail\""), body);
        assertTrue(body.contains("fileNames不能为空"), body);

        f.add("fileNames", "a.jpg,b.png");
        String ok = postForm("/event/reportEvent", f).getBody();
        assertTrue(ok.contains("\"result\":\"success\""), ok);
        assertTrue(ok.contains("事件上报成功"), ok);

        MultiValueMap<String, String> badSource = new LinkedMultiValueMap<>();
        badSource.add("eventDes", "测漏上报");
        badSource.add("userId", "u1");
        badSource.add("fileNames", "a.jpg");
        badSource.add("sourceId", "9");
        String bad = postForm("/event/reportEvent", badSource).getBody();
        assertTrue(bad.contains("\"result\":\"fail\""), bad);
        assertTrue(bad.contains("sourceId取值非法"), bad);

        badSource.set("sourceId", "2");
        badSource.set("eventReason", "测漏上报");
        String leak = postForm("/event/reportEvent", badSource).getBody();
        assertTrue(leak.contains("\"result\":\"success\""), leak);
    }

    @Test
    void reportEventAcceptsVideoOnlyAndOverlongVideoName() {
        MultiValueMap<String, String> videoOnly = new LinkedMultiValueMap<>();
        videoOnly.add("eventDes", "稽查视频取证");
        videoOnly.add("userId", "u1");
        videoOnly.add("videoFileNames", "V1795360325762.mp4");
        String ok = postForm("/event/reportEvent", videoOnly).getBody();
        assertTrue(ok.contains("\"result\":\"success\""), ok);

        MultiValueMap<String, String> tooLong = new LinkedMultiValueMap<>();
        tooLong.add("eventDes", "超长视频名");
        tooLong.add("userId", "u1");
        tooLong.add("videoFileNames", "V".repeat(300) + ".mp4");
        String longOk = postForm("/event/reportEvent", tooLong).getBody();
        assertTrue(longOk.contains("\"result\":\"success\""), longOk);
    }

    @Test
    void alarmMakeEventAndDoFile() {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("selectedId", "1,2");
        assertEquals("{\"result\":\"success\"}", postForm("/alarmInfo/makeEvent", f).getBody());
        assertEquals("{\"result\":\"success\"}", postForm("/alarmInfo/doFile", f).getBody());
    }

    @Test
    void dotAndMvcAliasesResolve() {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("eventIdString", "E1");
        String a = postForm("/event/doRegEvent.do", f).getBody();
        String b = postForm("/event/doRegEvent.mvc", f).getBody();
        assertEquals(a, b);
        assertFalse(a.isBlank());
    }

    @Test
    void writeEndpointsRejectGet() {
        HttpHeaders h = authHeaders();
        for (String p : new String[]{
                "/event/locationEventAddr", "/event/doRegEvent", "/event/doNotRegEvent", "/event/reportEvent",
                "/alarmInfo/makeEvent", "/alarmInfo/doFile",
                "/workLeak/makeLeakTask", "/workRepair/submitRepairMobile",
                "/workWaterSupply/finishWaterSupplyTask"}) {
            ResponseEntity<String> r = rest.exchange(p, HttpMethod.GET, new HttpEntity<>(h), String.class);
            assertEquals(405, r.getStatusCode().value(), p + " 应该 405（写接口只接 POST）");
        }
    }

    @Test
    void readEndpointsAcceptBothMethodsStill() {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        assertEquals(200, postForm("/dispatchReport/report/users", f).getStatusCode().value());
        assertEquals(200, get("/dispatchReport/report/users").getStatusCode().value());
    }
}
