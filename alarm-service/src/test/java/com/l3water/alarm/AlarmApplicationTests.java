package com.l3water.alarm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"l3.jwt.secret=alarm-test-secret-0123456789abcdef"})
@ActiveProfiles("test")
class AlarmApplicationTests {

    private static final String SECRET = "alarm-test-secret-0123456789abcdef";

    @Autowired
    private TestRestTemplate rest;

    private String token() {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"u-alarm\",\"name\":\"tester\",\"iat\":" + Instant.now().getEpochSecond()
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

    private ResponseEntity<String> get(String path) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token());
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(h), String.class);
    }

    @Test
    void unauthenticatedIs401() {
        assertEquals(401, rest.getForEntity("/alarm/_routes", String.class).getStatusCode().value());
    }

    @Test
    void routesExpose1() {
        String b = get("/alarm/_routes").getBody();
        assertNotNull(b);
        assertTrue(b.contains("\"businessCount\":1"), b);

        assertTrue(b.contains("dispatch-service") && b.contains("system-service"), b);
    }

    @Test
    void selftestExistsAndAdmitsInMemory() {

        String b = get("/alarm/_selftest").getBody();
        assertNotNull(b);
        assertTrue(b.contains("\"dbBacked\":false"), "test profile 没配业务库，必须如实报 false: " + b);
        assertTrue(b.contains("\"code\":0"), b);
        assertTrue(!b.contains("\"result\""), "不得被兜成 legacy_result 信封: " + b);
    }

    @Test
    void returnsCodeMsgDataEnvelope() {
        String b = get("/alarm/selectAlarmInfoByMaxTime").getBody();
        assertNotNull(b);
        assertTrue(b.contains("\"code\":0"), b);
        assertTrue(b.contains("\"msg\":\"\""), b);
        assertTrue(b.contains("\"data\":["), "data 必须是数组: " + b);

        assertTrue(!b.contains("\"result\""), b);
    }

    @Test
    void rowKeysAreLegacyEntityNames() {
        String b = get("/alarm/selectAlarmInfoByMaxTime").getBody();
        for (String k : new String[]{"id", "alarmCode", "alarmName", "alarmItem", "alarmTime", "alarmValue", "alarmStatus"}) {
            assertTrue(b.contains("\"" + k + "\""), "缺 key " + k + ": " + b);
        }

        assertTrue(b.contains("\"alarmStatus\""), "缺 alarmStatus: " + b);
    }

    @Test
    void dotAndMvcAliasesResolve() {
        assertEquals(get("/alarm/selectAlarmInfoByMaxTime").getBody(),
                get("/alarm/selectAlarmInfoByMaxTime.mvc").getBody());
    }
}
