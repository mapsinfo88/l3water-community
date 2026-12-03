package com.l3water.authportal.bridge;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class BpmTaskClient {

    private static final Logger log = LoggerFactory.getLogger(BpmTaskClient.class);

    private final RestTemplate rt = timedRestTemplate();
    private final ObjectMapper mapper = new ObjectMapper();
    private final String baseUrl;

    private static RestTemplate timedRestTemplate() {
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(8000);
        return new RestTemplate(factory);
    }

    public BpmTaskClient(
            @Value("${L3_BPM_SERVICE_URL:http://127.0.0.1:8186}") String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public List<Map<String, Object>> fetchTodos(String authorization, String assignee) {
        try {
            HttpHeaders headers = new HttpHeaders();
            if (authorization != null && !authorization.isBlank()) {
                headers.set(HttpHeaders.AUTHORIZATION, authorization);
            }
            StringBuilder url = new StringBuilder(baseUrl).append("/vdms/bpm/tasks");
            if (assignee != null && !assignee.isBlank()) {
                url.append("?assignee=").append(java.net.URLEncoder.encode(assignee, "UTF-8"));
            }
            ResponseEntity<String> resp = rt.exchange(
                    url.toString(), HttpMethod.GET,
                    new HttpEntity<>(headers), String.class);
            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                log.warn("bpm /vdms/bpm/tasks 返回非 2xx: {}", resp.getStatusCode());
                return List.of();
            }
            Map<String, Object> body = mapper.readValue(resp.getBody(),
                    new TypeReference<Map<String, Object>>() {});
            Object tasks = body.get("tasks");
            if (tasks instanceof List) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> list = (List<Map<String, Object>>) tasks;
                return list;
            }
            return List.of();
        } catch (Exception e) {

            log.error("调用 bpm /vdms/bpm/tasks 失败，降级为空待办", e);
            return List.of();
        }
    }
}
