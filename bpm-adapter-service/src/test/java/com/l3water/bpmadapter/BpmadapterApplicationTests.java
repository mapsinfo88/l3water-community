package com.l3water.bpmadapter;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "L3_BPM_DB_URL", matches = ".+")
class BpmadapterApplicationTests {

  @LocalServerPort
  int port;

  @Autowired
  TestRestTemplate rest;

  @Value("${l3.jwt.secret}")
  String jwtSecret;

  @Test
  void contextLoads() {
  }

  @Test
  void pingExposesEngineName() {
    String body = get("/vdms/bpm/ping");
    assertThat(body).contains("l3-mini-bpmn");
  }

  @Test
  void threeFlowDefinitionsAreParseable() {
    for (String v : new String[]{
        "7bf8e60d-41fd-426e-a6df-bbf77adb560b",
        "223c2027-5f6a-42a1-aa95-656e4d88f62f",
        "ce055469-c330-4b8f-9aae-ba1e66b66fca"}) {
      String body = get("/vdms/bpm/definitions/" + v);
      assertThat(body).contains("\"result\":\"success\"");
      assertThat(body).contains("startId");
    }
  }

  private String get(String path) {
    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(mintToken());
    ResponseEntity<String> resp = rest.exchange("http://localhost:" + port + path,
        HttpMethod.GET, new HttpEntity<>(headers), String.class);
    return resp.getBody();
  }

  private String mintToken() {
    try {
      Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
      String header = enc.encodeToString(
          "{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
      String payload = enc.encodeToString(("{\"sub\":\"l3water-ci\",\"name\":\"CI\","
          + "\"jti\":\"" + UUID.randomUUID() + "\","
          + "\"exp\":" + (Instant.now().getEpochSecond() + 3600)
          + ",\"iss\":\"l3-auth-portal\",\"aud\":\"l3-services\"}")
          .getBytes(StandardCharsets.UTF_8));
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      String sig = enc.encodeToString(mac.doFinal((header + "." + payload).getBytes(StandardCharsets.UTF_8)));
      return header + "." + payload + "." + sig;
    } catch (Exception e) {
      throw new IllegalStateException("测试 token 签发失败", e);
    }
  }
}
