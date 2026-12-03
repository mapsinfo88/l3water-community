package com.l3water.dispatch.bpm;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Component
public class BpmClient {

    private final RestTemplate rest = timedRestTemplate();
    private static RestTemplate timedRestTemplate() {
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(8000);
        return new RestTemplate(factory);
    }

    @Value("${l3.bpm.base-url:http://127.0.0.1:8186/vdms/bpm}")
    private String baseUrl;

    public Map<String, Object> start(String versionId, String businessKey,
                                     String startUserId, Map<String, Object> variables) {
        Map<String, Object> body = new HashMap<>();
        body.put("versionId", versionId);
        body.put("businessKey", businessKey);
        body.put("startUserId", startUserId);
        body.put("variables", variables == null ? Map.of() : variables);
        return post("/process/start", body);
    }

    public Map<String, Object> complete(String taskId, String userId, Map<String, Object> variables) {
        Map<String, Object> body = new HashMap<>();
        body.put("taskId", taskId);
        body.put("userId", userId);
        body.put("variables", variables == null ? Map.of() : variables);
        return post("/task/complete", body);
    }

    public Map<String, Object> claim(String taskId, String userId) {
        Map<String, Object> body = new HashMap<>();
        body.put("taskId", taskId);
        body.put("userId", userId);
        return post("/task/claim", body);
    }

    public Map<String, Object> terminate(String processInstanceId) {
        Map<String, Object> body = new HashMap<>();
        body.put("processInstanceId", processInstanceId);
        return post("/process/terminate", body);
    }

    public List<Map<String, Object>> activeTasks(String processInstanceId) {
        if (processInstanceId == null || processInstanceId.isBlank()) {
            return List.of();
        }
        try {
            HttpHeaders h = new HttpHeaders();
            String auth = currentAuthorization();
            if (auth != null) {
                h.set(HttpHeaders.AUTHORIZATION, auth);
            }

            ResponseEntity<List> r = rest.exchange(
                    baseUrl + "/tasks/by-process?processInstanceId=" + processInstanceId,
                    HttpMethod.GET, new HttpEntity<>(h), List.class);
            List<?> body = r.getBody();
            if (body == null) {
                return List.of();
            }
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> list = (List<Map<String, Object>>) body;
            return list;
        } catch (Exception e) {
            return List.of();
        }
    }

    public boolean systemComment(String taskId, String message) {
        if (taskId == null || taskId.isBlank() || message == null || message.isBlank()) {
            return false;
        }
        try {
            HttpHeaders h = new HttpHeaders();
            String auth = currentAuthorization();
            if (auth != null) {
                h.set(HttpHeaders.AUTHORIZATION, auth);
            }
            String url = baseUrl + "/tasks/" + taskId + "/system-comment?message="
                    + java.net.URLEncoder.encode(message, java.nio.charset.StandardCharsets.UTF_8);
            ResponseEntity<Map> r = rest.exchange(url, HttpMethod.POST, new HttpEntity<>(h), Map.class);
            Map<String, Object> m = r.getBody();
            return m != null && Boolean.TRUE.equals(m.get("success"));
        } catch (Exception e) {
            return false;
        }
    }

    public Boolean processActive(String processInstanceId) {
        if (processInstanceId == null || processInstanceId.isBlank()) {
            return Boolean.FALSE;
        }
        try {
            HttpHeaders h = new HttpHeaders();
            String auth = currentAuthorization();
            if (auth != null) {
                h.set(HttpHeaders.AUTHORIZATION, auth);
            }
            ResponseEntity<Map> r = rest.exchange(
                    baseUrl + "/process/active?processInstanceId=" + processInstanceId,
                    HttpMethod.GET, new HttpEntity<>(h), Map.class);
            Map<String, Object> m = r.getBody();
            if (m == null || !"success".equals(String.valueOf(m.get("result")))) {
                return null;
            }
            Object active = m.get("active");
            if (active instanceof Boolean b) {
                return b;
            }
            return Boolean.valueOf(String.valueOf(active));
        } catch (Exception e) {
            return null;
        }
    }

    private Map<String, Object> post(String path, Map<String, Object> body) {
        try {
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_JSON);
            String auth = currentAuthorization();
            if (auth != null) {
                h.set(HttpHeaders.AUTHORIZATION, auth);
            }
            ResponseEntity<Map> r = rest.exchange(baseUrl + path, HttpMethod.POST,
                    new HttpEntity<>(body, h), Map.class);
            Map<String, Object> m = r.getBody();
            return m == null ? Map.of("result", "fail", "message", "bpm-adapter 无响应") : m;
        } catch (Exception e) {
            Map<String, Object> m = new HashMap<>();
            m.put("result", "fail");
            m.put("message", "bpm-adapter 调用失败：" + e.getMessage());
            return m;
        }
    }

    private String currentAuthorization() {
        try {
            ServletRequestAttributes a = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            return a == null ? null : a.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
        } catch (Exception e) {
            return null;
        }
    }
}
