package com.l3water.leak.bpm;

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

    public Map<String, Object> runtimeTasks(String scope, int pageSize) {
        String path = "/runtime/tasks?scope=" + (scope == null ? "todo" : scope)
                + "&pageSize=" + Math.min(Math.max(pageSize, 1), 200);
        try {
            HttpHeaders h = new HttpHeaders();
            String auth = currentAuthorization();
            if (auth != null) {
                h.set(HttpHeaders.AUTHORIZATION, auth);
            }
            ResponseEntity<Map> r = rest.exchange(baseUrl + path, HttpMethod.GET,
                    new HttpEntity<>(h), Map.class);
            Map<String, Object> m = r.getBody();
            if (m != null) {
                return m;
            }
            Map<String, Object> empty = new HashMap<>();
            empty.put("code", 1);
            empty.put("msg", "bpm-adapter 无响应");
            empty.put("data", Map.of());
            return empty;
        } catch (Exception e) {
            Map<String, Object> m = new HashMap<>();
            m.put("code", 1);
            m.put("msg", "bpm-adapter 调用失败：" + e.getMessage());
            m.put("data", Map.of());
            return m;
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

    public boolean taskExists(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return false;
        }
        return "1".equals(postText("/task/exists?taskId=" + enc(taskId)));
    }

    public boolean taskExistsBatch(List<String> taskIds) {
        if (taskIds == null || taskIds.isEmpty()) {
            return false;
        }
        return "1".equals(postText("/task/existsBatch?taskIdsStr=" + enc(String.join(",", taskIds))));
    }

    private String postText(String pathAndQuery) {
        try {
            HttpHeaders h = new HttpHeaders();
            String auth = currentAuthorization();
            if (auth != null) {
                h.set(HttpHeaders.AUTHORIZATION, auth);
            }
            ResponseEntity<String> r = rest.exchange(baseUrl + pathAndQuery, HttpMethod.POST,
                    new HttpEntity<>(h), String.class);
            String body = r.getBody();
            return body == null ? "-1" : body.trim();
        } catch (Exception e) {
            return "-1";
        }
    }

    private static String enc(String v) {
        return java.net.URLEncoder.encode(v, java.nio.charset.StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    public String processInstanceIdOf(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return null;
        }
        Map<String, Object> r = getMap("/tasks/" + enc(taskId));
        Object data = r.get("data");
        if (!(data instanceof Map)) {
            return null;
        }
        Object pid = ((Map<String, Object>) data).get("processInstanceId");
        return pid == null ? null : String.valueOf(pid);
    }

    private Map<String, Object> getMap(String path) {
        try {
            HttpHeaders h = new HttpHeaders();
            String auth = currentAuthorization();
            if (auth != null) {
                h.set(HttpHeaders.AUTHORIZATION, auth);
            }
            ResponseEntity<Map> r = rest.exchange(baseUrl + path, HttpMethod.GET,
                    new HttpEntity<>(h), Map.class);
            Map<String, Object> m = r.getBody();
            return m == null ? Map.of() : m;
        } catch (Exception e) {
            return Map.of();
        }
    }
}
