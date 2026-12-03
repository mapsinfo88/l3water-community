package com.l3water.authportal.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final List<String> allowedOrigins;

    public CorsConfig(@Value("${auth.cors.allowed-origins:"
            + "http://localhost:5273,http://localhost:5173,http://127.0.0.1:5173,"
            + "http://localhost:8080,http://localhost:3000,"
            + "http://l3-web.lan:5273,http://l3-web.lan:5173,"
            + "http://l3-web.lan:8080,http://l3-web.lan:3000}") String csv) {
        this.allowedOrigins = parse(csv);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (allowedOrigins.isEmpty()) {
            return;
        }
        registry.addMapping("/**")
                .allowedOrigins(allowedOrigins.toArray(new String[0]))

                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type")
                .maxAge(3600);
    }

    private static List<String> parse(String csv) {
        if (csv == null || "none".equalsIgnoreCase(csv.trim())) {
            return List.of();
        }
        return List.of(csv.split(",")).stream().map(String::trim)
                .filter(s -> !s.isEmpty()).toList();
    }
}
