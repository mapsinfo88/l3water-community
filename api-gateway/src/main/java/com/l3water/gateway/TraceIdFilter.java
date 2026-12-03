package com.l3water.gateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
@Order(-100)
public class TraceIdFilter implements WebFilter, Ordered {

  public static final String HEADER = "X-Trace-Id";
  private static final Logger log = LoggerFactory.getLogger(TraceIdFilter.class);

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
    String incoming = exchange.getRequest().getHeaders().getFirst(HEADER);
    String traceId = (incoming == null || incoming.isBlank())
        ? UUID.randomUUID().toString().replace("-", "").substring(0, 16)
        : incoming;

    ServerWebExchange mutated = exchange.mutate()
        .request(r -> r.headers(h -> h.set(HEADER, traceId)))
        .build();
    mutated.getResponse().getHeaders().set(HEADER, traceId);

    long start = System.currentTimeMillis();
    String path = exchange.getRequest().getPath().value();
    String method = exchange.getRequest().getMethod().name();

    return chain.filter(mutated).doFinally(sig -> {
      long cost = System.currentTimeMillis() - start;
      Integer status = mutated.getResponse().getStatusCode() == null
          ? null : mutated.getResponse().getStatusCode().value();
      log.info("[gateway] {} {} -> {} {}ms traceId={}", method, path, status, cost, traceId);
    });
  }

  @Override
  public int getOrder() {
    return -100;
  }
}
