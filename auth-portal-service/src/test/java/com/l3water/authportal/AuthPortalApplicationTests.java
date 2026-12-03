package com.l3water.authportal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {

        "auth.users=testuser:test123,admin:admin123",
        "auth.jwt.secret=test-secret-0123456789abcdef",
        "auth.jwt.ttl-seconds=3600",
        "L3_SYSTEM_SERVICE_URL=http://127.0.0.1:8991",
        "L3_BPM_SERVICE_URL=http://127.0.0.1:8991"
})
class AuthPortalApplicationTests {

    @Autowired
    private TestRestTemplate rest;

    private static final String BASE = "";

    @Test
    void contextLoads() {
    }

    @Test
    void loginWrongPasswordReturnsCode1() {
        ResponseEntity<Map> resp = postForm("/auth/login/doLogin", "testuser", "wrong");
        assertThat(resp.getStatusCode().value()).isEqualTo(200);
        assertThat(resp.getBody().get("code")).isEqualTo(1);
        assertThat((String) resp.getBody().get("msg")).contains("用户名密码有误");
    }

    @Test
    void loginSuccessIssuesTokenAndSessionInfoRoundTrips() {
        ResponseEntity<Map> login = postForm("/auth/login/doLogin", "admin", "admin123");
        assertThat(login.getBody().get("code")).isEqualTo(0);
        Map data = (Map) login.getBody().get("data");
        assertThat(data).isNotNull();
        String token = (String) data.get("token");
        assertThat(token).isNotBlank();
        assertThat(data.get("tokenType")).isEqualTo("Bearer");

        ResponseEntity<Map> info = getWithToken("/auth/session/info", token);
        assertThat(info.getBody().get("code")).isEqualTo(0);
        Map infoData = (Map) info.getBody().get("data");
        assertThat((Map) infoData.get("user")).containsEntry("userName", "admin");
        assertThat((Map) infoData.get("dhccUser")).containsKey("userId");

        ResponseEntity<Map> anon = rest.getForEntity(BASE + "/auth/session/info", Map.class);
        assertThat(anon.getStatusCode().value()).isEqualTo(401);
        assertThat(anon.getBody().get("code")).isEqualTo(1);
    }

    @Test
    void loginRejectedForNormalUserWhenMenuServiceDown() {
        ResponseEntity<Map> resp = postForm("/auth/login/doLogin", "testuser", "test123");
        assertThat(resp.getStatusCode().value()).isEqualTo(200);
        assertThat(resp.getBody().get("code")).isEqualTo(1);
        assertThat((String) resp.getBody().get("msg")).contains("系统权限服务暂不可用");
    }

    @Test
    void menuListRequiresTokenAndDegradesWhenBridgeUnreachable() {
        ResponseEntity<Map> anon = rest.getForEntity(BASE + "/auth/menu/list", Map.class);
        assertThat(anon.getStatusCode().value()).isEqualTo(401);
        assertThat(anon.getBody().get("code")).isEqualTo(1);

        String token = loginAndGetToken();
        ResponseEntity<Map> menu = getWithToken("/auth/menu/list", token);
        assertThat(menu.getBody().get("code")).isEqualTo(0);
        assertThat(menu.getBody().get("data")).isInstanceOf(java.util.List.class);
        assertThat((java.util.List) menu.getBody().get("data")).isEmpty();
    }

    @Test
    void todoListRequiresTokenAndReturnsEmptyUntilBpmAdapterReady() {
        String token = loginAndGetToken();
        ResponseEntity<Map> todo = getWithToken("/auth/todo/list", token);
        assertThat(todo.getBody().get("code")).isEqualTo(0);
        assertThat((java.util.List) todo.getBody().get("data")).isEmpty();
    }

    @Test
    void logoutRevokesToken() {
        String token = loginAndGetToken();
        ResponseEntity<Map> logout = postWithToken("/auth/login/doLogOut", token);
        assertThat(logout.getBody().get("code")).isEqualTo(0);

        ResponseEntity<Map> after = getWithToken("/auth/session/info", token);

        assertThat(after.getStatusCode().value()).isEqualTo(401);
        assertThat(after.getBody().get("code")).isEqualTo(1);
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = loginAndGetToken();
        String bad = token.substring(0, token.length() - 2)
                + (token.endsWith("aa") ? "bb" : "aa");
        ResponseEntity<Map> resp = getWithToken("/auth/session/info", bad);
        assertThat(resp.getStatusCode().value()).isEqualTo(401);
        assertThat(resp.getBody().get("code")).isEqualTo(1);
    }

    @Test
    void selftestReportsAssembledAuthBackend() {
        ResponseEntity<Map> resp = rest.getForEntity(BASE + "/auth/_selftest", Map.class);
        assertThat(resp.getStatusCode().value()).isEqualTo(200);
        assertThat(resp.getBody().get("code")).isEqualTo(0);
        Map data = (Map) resp.getBody().get("data");
        assertThat(data.get("service")).isEqualTo("auth-portal-service");
        assertThat(data.get("users")).isEqualTo("in-memory");
        assertThat(data.get("revokeStore")).isEqualTo("in-process");
        assertThat(data.get("crossServiceRevocation")).isEqualTo(Boolean.FALSE);
    }

    private String loginAndGetToken() {

        ResponseEntity<Map> login = postForm("/auth/login/doLogin", "admin", "admin123");
        assertThat(login.getBody().get("code")).isEqualTo(0);
        return (String) ((Map) login.getBody().get("data")).get("token");
    }

    private ResponseEntity<Map> postForm(String path, String username, String pwd) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        String body = "username=" + username + "&userpwd=" + pwd;
        return rest.exchange(BASE + path, HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);
    }

    private ResponseEntity<Map> getWithToken(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return rest.exchange(BASE + path, HttpMethod.GET, new HttpEntity<>(headers), Map.class);
    }

    private ResponseEntity<Map> postWithToken(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return rest.exchange(BASE + path, HttpMethod.POST, new HttpEntity<>(headers), Map.class);
    }
}
