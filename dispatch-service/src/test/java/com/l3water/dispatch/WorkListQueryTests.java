package com.l3water.dispatch;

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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"l3.jwt.secret=integration-test-secret-0123456789abcdef"})
@ActiveProfiles("test")
class WorkListQueryTests {

    private static final String SECRET = "integration-test-secret-0123456789abcdef";
    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private TestRestTemplate rest;

    private String token() {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"u-wq\",\"name\":\"tester\",\"iat\":" + Instant.now().getEpochSecond()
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

    private JsonNode dataOf(String body) throws Exception {
        JsonNode root = JSON.readTree(body);
        assertEquals(0, root.get("code").asInt(), body);
        assertTrue(!root.has("result"), "不能混 {result,message} 信封: " + body);
        return root.get("data");
    }

    @Test
    void unauthenticatedIs401() {
        assertEquals(401, rest.getForEntity("/workLeak/listPage", String.class).getStatusCode().value());
    }

    @Test
    void listPageIsCodeEnvelopeWithPageObject() throws Exception {
        JsonNode data = dataOf(get("/workLeak/listPage").getBody());
        assertEquals(3, data.get("total").asLong());
        assertEquals(3, data.get("dataList").size());
        assertEquals(1, data.get("pageNo").asInt());
        assertTrue(data.get("dataList").get(0).has("Leak_ID"), "key 必须是表列原样: " + data);
    }

    @Test
    void orderedBySendTimeDesc() throws Exception {
        JsonNode data = dataOf(get("/workLeak/listPage").getBody());
        assertEquals("L3WQ-C", data.get("dataList").get(0).get("Leak_ID").asText());
        assertEquals("L3WQ-A", data.get("dataList").get(2).get("Leak_ID").asText());
    }

    @Test
    void statusFilterDropsInvalidValues() throws Exception {
        JsonNode all = dataOf(get("/workLeak/listPage?taskStatus=1,5").getBody());
        assertEquals(2, all.get("total").asLong());

        JsonNode full = dataOf(get("/workLeak/listPage?taskStatus=9,X").getBody());
        assertEquals(3, full.get("total").asLong());
    }

    @Test
    void keywordMatchesPkAndAddr() throws Exception {
        assertEquals(1, dataOf(get("/workLeak/listPage?keyword=L3WQ-B").getBody()).get("total").asLong());
        assertEquals(1, dataOf(get("/workLeak/listPage?keyword=幸福街").getBody()).get("total").asLong());
        assertEquals(0, dataOf(get("/workLeak/listPage?keyword=不存在").getBody()).get("total").asLong());
    }

    @Test
    void badTimeFormatIsBusinessFail() {
        ResponseEntity<String> r = get("/workLeak/listPage?startTime=not-a-date");
        assertEquals(200, r.getStatusCode().value());
        JsonNode root;
        try {
            root = JSON.readTree(r.getBody());
        } catch (Exception e) {
            throw new IllegalStateException(r.getBody());
        }
        assertEquals(1, root.get("code").asInt(), r.getBody());
        assertTrue(root.get("msg").asText().contains("时间格式转换"), r.getBody());
    }

    @Test
    void pagingMathHolds() throws Exception {
        JsonNode p1 = dataOf(get("/workLeak/listPage?pageNo=1&pageSize=2").getBody());
        assertEquals(3, p1.get("total").asLong());
        assertEquals(2, p1.get("pages").asInt());
        assertEquals(2, p1.get("dataList").size());
        JsonNode p2 = dataOf(get("/workLeak/listPage?pageNo=2&pageSize=2").getBody());
        assertEquals(1, p2.get("dataList").size());

        JsonNode p9 = dataOf(get("/workLeak/listPage?pageNo=9&pageSize=2").getBody());
        assertEquals(0, p9.get("dataList").size());
        assertEquals(3, p9.get("total").asLong());
    }

    @Test
    void detailFoundAndMissing() throws Exception {
        JsonNode d1 = dataOf(get("/workLeak/detail?id=L3WQ-B").getBody());
        assertEquals("学院路 2 号", d1.get("Leak_addr").asText());

        JsonNode d2 = dataOf(get("/workLeak/detail?id=nope").getBody());
        assertTrue(d2.isNull(), "查无应 data:null: " + d2);
    }

    @Test
    void emptyDomainReturnsEmptyPage() throws Exception {
        JsonNode d = dataOf(get("/workRepair/listPage").getBody());
        assertEquals(0, d.get("total").asLong());
        assertEquals(0, d.get("dataList").size());
    }

    @Test
    void dotAliasMatches() throws Exception {
        assertEquals(get("/workLeak/listPage").getBody(), get("/workLeak/listPage.mvc").getBody());
    }
}
