package com.l3water.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@Order(-2)
public class JsonNotFoundHandler implements ErrorWebExceptionHandler {

  private final ObjectMapper objectMapper;

  public JsonNotFoundHandler(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  @Override
  public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
    if (!(isNotFound(ex))) {

      return Mono.error(ex);
    }
    ServerHttpResponse response = exchange.getResponse();
    response.setStatusCode(HttpStatus.NOT_FOUND);
    response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

    String path = exchange.getRequest().getPath().value();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", 1);
    body.put("msg", "NOT_FOUND: no microservice is bound to " + path
        + " (domain not cut yet, no legacy-war fallback)");
    body.put("data", null);

    DataBufferFactory factory = response.bufferFactory();
    try {
      byte[] bytes = objectMapper.writeValueAsBytes(body);
      DataBuffer buffer = factory.wrap(bytes);
      return response.writeWith(Mono.just(buffer));
    } catch (Exception e) {
      byte[] fallback = ("{\"code\":1,\"msg\":\"NOT_FOUND\",\"data\":null}")
          .getBytes(StandardCharsets.UTF_8);
      return response.writeWith(Mono.just(factory.wrap(fallback)));
    }
  }

  private boolean isNotFound(Throwable ex) {
    if (ex instanceof ResponseStatusException rse) {
      return rse.getStatusCode().value() == 404;
    }

    Throwable cause = ex.getCause();
    while (cause != null && cause != ex) {
      if (cause instanceof ResponseStatusException rse && rse.getStatusCode().value() == 404) {
        return true;
      }
      cause = cause.getCause();
    }
    return false;
  }
}
