package com.l3water.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayApplicationTests {

  @Autowired
  WebTestClient client;

  @Test
  void contextLoads() {
  }

  @Test
  void routeTableExposed() {
    client.get().uri("/gateway/_routes").exchange()
        .expectStatus().isOk()
        .expectBody()
        .jsonPath("$.service").isEqualTo("api-gateway")
        .jsonPath("$.mode").isEqualTo("full-cut (no legacy-war fallback)")
        .jsonPath("$.routes").isArray()

        .jsonPath("$.routes.length()").isEqualTo(15)

        .jsonPath("$.routes[?(@.id == 'mapping-console')]").exists();
  }

  @Test
  void cutDomainSurfacesAsJson404() {

    client.get().uri("/vdms/_uncut-sentinel/go.do").exchange()
        .expectStatus().isNotFound()
        .expectHeader().contentTypeCompatibleWith(org.springframework.http.MediaType.APPLICATION_JSON)
        .expectBody()
        .jsonPath("$.code").isEqualTo(1)
        .jsonPath("$.msg").value(msg ->
            assertThat(String.valueOf(msg)).contains("NOT_FOUND").contains("/vdms/_uncut-sentinel"));
  }

  @Test
  void traceIdEchoedOnResponse() {
    client.get().uri("/gateway/_routes")
        .header(TraceIdFilter.HEADER, "test-trace-123")
        .exchange()
        .expectHeader().valueEquals(TraceIdFilter.HEADER, "test-trace-123");
  }
}
