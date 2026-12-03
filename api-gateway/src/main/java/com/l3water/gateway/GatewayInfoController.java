package com.l3water.gateway;

import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
public class GatewayInfoController {

  private final RouteLocator routeLocator;

  public GatewayInfoController(RouteLocator routeLocator) {
    this.routeLocator = routeLocator;
  }

  @GetMapping("/gateway/_routes")
  public Mono<Map<String, Object>> routes() {
    Flux<Map<String, Object>> items = routeLocator.getRoutes()
        .sort((a, b) -> String.valueOf(a.getId()).compareTo(String.valueOf(b.getId())))
        .map(this::describe);
    return items.collectList().map(list -> {
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("service", "api-gateway");
      out.put("port", 8180);
      out.put("mode", "full-cut (no legacy-war fallback)");
      out.put("identity", "gateway is transport-only; auth enforced downstream (HTTP 401)");
      out.put("corsEnv", "L3_GATEWAY_CORS_ORIGINS (set 'none' for same-origin production)");
      out.put("uncutDomainBehavior", "404 + {code:1, msg:NOT_FOUND...}");
      out.put("routes", list);
      return out;
    });
  }

  private Map<String, Object> describe(Route route) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", route.getId());
    m.put("target", String.valueOf(route.getUri()));
    m.put("predicates", route.getPredicate().toString());
    return m;
  }
}
