package com.l3water.file;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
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

import com.l3water.file.question.QuestionQueryPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"l3.jwt.secret=file-test-secret-0123456789abcdef"})
@ActiveProfiles("test")
class FileApplicationTests {

    private static final String SECRET = "file-test-secret-0123456789abcdef";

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
    private QuestionQueryPort db;

    private String token() {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"u-file\",\"name\":\"tester\",\"iat\":" + Instant.now().getEpochSecond()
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
        assertEquals(401, rest.getForEntity("/file/_routes", String.class).getStatusCode().value());
    }

    @Test
    void routesExpose11AndNoLongerBlocked() {

        ResponseEntity<String> r = get("/file/_routes");
        assertEquals(200, r.getStatusCode().value());
        String b = r.getBody();
        assertNotNull(b);
        assertTrue(b.contains("\"businessCount\":11"), b);
        assertTrue(b.contains("attachment/baiduUpload"), b);
        assertTrue(b.contains("productdata"), "datasources 应指名 productdata: " + b);
        assertTrue(b.contains("\"blocked\":[]"), "blocked 应为空: " + b);
    }

    @Test
    void envelopeIsCodeMsgData() {
        ResponseEntity<String> r = post("/question/insertQuestion", form("question_Title", "井盖破损"));
        assertEquals(200, r.getStatusCode().value());
        String b = r.getBody();
        assertNotNull(b);
        assertTrue(b.contains("\"code\":0"), "code 必须是整数 0: " + b);
        assertTrue(b.contains("\"msg\":\"\""), b);
        assertTrue(b.contains("\"data\":null"), b);
        assertTrue(!b.contains("\"result\""), "不该出现 result 键: " + b);
    }

    @Test
    void insertQuestionForcesStateAndTakesUserFromToken() {
        post("/question/insertQuestion", form(
                "question_Title", "测试标题", "question_State", "已处理", "person_ID", "hacker"));
        Map<String, Object> row = findRow("测试标题");
        assertNotNull(row, "应该插进去了");
        assertEquals("未处理", String.valueOf(row.get("question_State")), "状态必须被强制成未处理");
        assertEquals("u-file", String.valueOf(row.get("person_ID")), "上报人必须取 token 的 sub");
        assertNotNull(row.get("question_Time"));
    }

    @Test
    void insertSelectiveKeepsIncomingState() {
        post("/question/insertSelective", form(
                "question_ID", "9001", "question_Title", "选择性插入",
                "question_State", "已处理", "person_ID", "u-x"));
        Map<String, Object> row = findRow("选择性插入");
        assertNotNull(row);
        assertEquals("已处理", String.valueOf(row.get("question_State")), "insertSelective 不覆盖状态");
    }

    @Test
    void updateResultAndState() {
        post("/question/insertSelective", form(
                "question_ID", "9002", "question_Title", "待更新", "question_State", "未处理"));
        ResponseEntity<String> r = post("/question/updateQuestionByQuestion_ID",
                form("question_ID", "9002", "question_Result", "已修复", "question_State", "已处理"));
        assertTrue(r.getBody().contains("\"code\":0"), r.getBody());
        Map<String, Object> row = findRow("待更新");
        assertEquals("已修复", String.valueOf(row.get("question_Result")));
        assertEquals("已处理", String.valueOf(row.get("question_State")));
    }

    @Test
    void updateMissingIdStillReturnsSuccess() {
        ResponseEntity<String> r = post("/question/updateQuestionByQuestion_ID",
                form("question_ID", "999999", "question_State", "已处理"));
        assertTrue(r.getBody().contains("\"code\":0"), r.getBody());
    }

    @Test
    void updateWithoutIdFails() {
        ResponseEntity<String> r = post("/question/updateQuestionByQuestion_ID", form("question_State", "已处理"));
        assertTrue(r.getBody().contains("\"code\":1"), r.getBody());
    }

    @Test
    void selectByTimeOnlyDoesNotBlowUp() {

        ResponseEntity<String> r = post("/question/selectQuestionByStateOrTime",
                form("startTime", "2020-01-01 00:00:00", "endTime", "2030-01-01 00:00:00"));
        assertEquals(200, r.getStatusCode().value());
        assertTrue(r.getBody().contains("\"code\":0"), r.getBody());
        assertTrue(r.getBody().contains("\"data\":["), r.getBody());
    }

    @Test
    void badTimeFormatReturnsFailWithChineseMessage() {
        ResponseEntity<String> r = post("/question/selectQuestionByStateOrTime",
                form("startTime", "2026/01/01", "endTime", "xx"));
        assertTrue(r.getBody().contains("\"code\":1"), r.getBody());
        assertTrue(r.getBody().contains("时间格式转换发生异常"), r.getBody());
    }

    @Test
    void countsGroupByStateShape() {
        ResponseEntity<String> r = get("/question/selectCountsGroupByStateOrTime");
        assertTrue(r.getBody().contains("\"Question_State\""), r.getBody());
        assertTrue(r.getBody().contains("\"counts\""), r.getBody());
    }

    @Test
    void pageReturnsPageResultShape() {
        ResponseEntity<String> r = get("/question/selectQuestionByStateOrTimePage?pageNo=1&PageSize=2");
        String b = r.getBody();
        assertNotNull(b);
        for (String k : new String[]{"dataList", "pageNo", "pageSize", "total", "pages"}) {
            assertTrue(b.contains("\"" + k + "\""), "PageResult 缺 " + k + ": " + b);
        }
        assertTrue(b.contains("\"pageNo\":1"), b);
        assertTrue(b.contains("\"pageSize\":2"), b);
    }

    @Test
    void writeEndpointsRejectGet() {
        for (String p : new String[]{"/question/insertQuestion", "/question/insertSelective",
                "/question/updateQuestionByQuestion_ID"}) {
            assertEquals(405, get(p).getStatusCode().value(), p + " 应该 405");
        }
    }

    @Test
    void readEndpointsAcceptBoth() {
        assertEquals(200, get("/question/selectCountsGroupByStateOrTime").getStatusCode().value());
        assertEquals(200, post("/question/selectCountsGroupByStateOrTime", form()).getStatusCode().value());
    }

    private Map<String, Object> findRow(String title) {
        for (Map<String, Object> r : db.selectByStateOrTime(null, null, null)) {
            if (title.equals(String.valueOf(r.get("question_Title")))) {
                return r;
            }
        }
        return null;
    }
}
