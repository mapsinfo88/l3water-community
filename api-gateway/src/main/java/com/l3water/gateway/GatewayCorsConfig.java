package com.l3water.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import org.springframework.web.server.WebFilter;

import java.util.Arrays;
import java.util.List;

@Configuration
public class GatewayCorsConfig {

  @Bean
  public WebFilter gatewayCorsWebFilter(
      @Value("${l3.gateway.cors-origins:}") String rawOrigins) {

    List<String> origins = Arrays.stream(rawOrigins.split(","))
        .map(String::trim)
        .filter(s -> !s.isEmpty() && !"none".equalsIgnoreCase(s))
        .toList();

    if (origins.isEmpty()) {

      return (exchange, chain) -> chain.filter(exchange);
    }

    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(origins);

    config.setAllowedMethods(
        Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(List.of("*"));
    config.setExposedHeaders(List.of("X-Trace-Id"));
    config.setAllowCredentials(true);
    config.setMaxAge(3600L);

    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", config);
    return new CorsWebFilter(source);
  }
}
