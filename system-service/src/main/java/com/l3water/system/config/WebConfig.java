package com.l3water.system.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.l3water.system.web.OperationLogInterceptor;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final List<String> allowedOrigins;
    private final OperationLogInterceptor operationLogInterceptor;

    public WebConfig(@Value("${l3.system.cors.allowed-origins:"
            + "http://localhost:5273,http://localhost:5173,http://127.0.0.1:5173,"
            + "http://localhost:8080,http://localhost:3000,"
            + "http://l3-web.lan:5273,http://l3-web.lan:5173,"
            + "http://l3-web.lan:8080,http://l3-web.lan:3000}") String csv,
                     OperationLogInterceptor operationLogInterceptor) {
        this.allowedOrigins = parse(csv);
        this.operationLogInterceptor = operationLogInterceptor;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (allowedOrigins.isEmpty()) {
            return;
        }
        registry.addMapping("/**")
                .allowedOrigins(allowedOrigins.toArray(new String[0]))
                .allowedMethods("GET", "POST", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type")
                .maxAge(3600);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(operationLogInterceptor).addPathPatterns("/system/**");
    }

    private static List<String> parse(String csv) {
        if (csv == null || "none".equalsIgnoreCase(csv.trim())) {
            return List.of();
        }
        return List.of(csv.split(",")).stream().map(String::trim)
                .filter(s -> !s.isEmpty()).toList();
    }
}
