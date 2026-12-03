package com.l3water.authportal.bridge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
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
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class SystemMenuClient {

    private static final Logger log = LoggerFactory.getLogger(SystemMenuClient.class);

    private final RestTemplate rt = timedRestTemplate();
    private final ObjectMapper mapper = new ObjectMapper();
    private final String baseUrl;

    private static RestTemplate timedRestTemplate() {
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(8000);
        return new RestTemplate(factory);
    }

    private static final Map<String, String> TOP_CODE = Map.of(

            "管网管理", "GIS",
            "GIS分析", "GIS",
            "调度管理", "DISPATCH",
            "在线监测", "MONITOR",
            "测漏管理", "LEAK",
            "设施维护管理", "EQUIP",
            "绩效分析", "KPI",
            "系统设置", "SYSTEM",
            "系统管理", "SYSTEM",

            "组织管理", "SYSTEM");

    public SystemMenuClient(
            @Value("${L3_SYSTEM_SERVICE_URL:http://127.0.0.1:8192}") String baseUrl) {
        this.baseUrl = baseUrl;
    }

    private List<Map<String, Object>> fetchFlat(String authorization) {
        try {
            return fetchFlatRequired(authorization);
        } catch (Exception e) {
            log.error("调用 system /vdms/system/menu/my 失败，降级为空菜单", e);
            return List.of();
        }
    }

    private List<Map<String, Object>> fetchFlatRequired(String authorization) {
        HttpHeaders headers = new HttpHeaders();
        if (authorization != null && !authorization.isBlank()) {
            headers.set(HttpHeaders.AUTHORIZATION, authorization);
        }
        ResponseEntity<String> resp;
        try {
            resp = rt.exchange(
                    baseUrl + "/vdms/system/menu/my", HttpMethod.GET,
                    new HttpEntity<>(headers), String.class);
        } catch (RestClientException e) {
            if (e instanceof HttpStatusCodeException statusError) {
                throw new IllegalStateException(
                        "system menu/my 请求失败，HTTP " + statusError.getStatusCode().value(), e);
            }
            throw new IllegalStateException("system menu/my 请求失败", e);
        }
        if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
            throw new IllegalStateException("system menu/my 返回非 2xx 或空响应：" + resp.getStatusCode());
        }
        try {
            return mapper.readValue(resp.getBody(),
                    new TypeReference<List<Map<String, Object>>>() {});
        } catch (Exception e) {
            throw new IllegalStateException("system menu/my 响应无法解析", e);
        }
    }

    private Map<String, Map<String, Object>> fetchMenuMeta(String authorization) {
        try {
            HttpHeaders headers = new HttpHeaders();
            if (authorization != null && !authorization.isBlank()) {
                headers.set(HttpHeaders.AUTHORIZATION, authorization);
            }
            ResponseEntity<String> resp = rt.exchange(
                    baseUrl + "/vdms/system/menu/tree", HttpMethod.GET,
                    new HttpEntity<>(headers), String.class);
            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                log.warn("system menu/tree 返回非 2xx: {}", resp.getStatusCode());
                return Map.of();
            }
            List<Map<String, Object>> rows = mapper.readValue(resp.getBody(),
                    new TypeReference<List<Map<String, Object>>>() {});
            Map<String, Map<String, Object>> byId = new LinkedHashMap<>();
            for (Map<String, Object> m : rows) {
                String id = str(m, "menuId");
                if (!id.isBlank()) {
                    byId.put(id, m);
                }
            }
            return byId;
        } catch (Exception e) {

            log.warn("拉取菜单元数据失败，组树不补结构祖先：{}", e.getMessage());
            return Map.of();
        }
    }

    public List<Map<String, Object>> fetchMenuTree(String authorization) {
        return buildTree(fetchFlat(authorization), fetchMenuMeta(authorization));
    }

    public List<String> collectMenuNames(String authorization) {
        return collectMenuNamesFrom(fetchFlat(authorization));
    }

    public List<String> collectMenuNamesStrict(String authorization) {
        return collectMenuNamesFrom(fetchFlatRequired(authorization));
    }

    private List<String> collectMenuNamesFrom(List<Map<String, Object>> rows) {
        java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
        for (Map<String, Object> m : rows) {
            String name = str(m, "menuName");
            if (!name.isBlank()) {
                names.add(name);
            }
        }
        return new ArrayList<>(names);
    }

    private List<Map<String, Object>> buildTree(
            List<Map<String, Object>> flat, Map<String, Map<String, Object>> meta) {
        if (flat == null || flat.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> rows = new ArrayList<>(flat);

        if (meta != null && !meta.isEmpty()) {
            java.util.Set<String> present = new java.util.LinkedHashSet<>();
            for (Map<String, Object> m : rows) {
                present.add(str(m, "menuId"));
            }
            for (int i = 0; i < rows.size(); i++) {
                String pid = str(rows.get(i), "parentId");
                java.util.Set<String> seen = new java.util.HashSet<>();
                while (!isRoot(pid) && !present.contains(pid) && seen.add(pid)) {
                    Map<String, Object> parent = meta.get(pid);
                    if (parent == null || Boolean.TRUE.equals(parent.get("disabled"))) {
                        break;
                    }
                    rows.add(parent);
                    present.add(pid);
                    pid = str(parent, "parentId");
                }
            }
        }
        Map<String, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Map<String, Object> m : rows) {
            byId.put(str(m, "menuId"), toNode(m));
        }
        List<Map<String, Object>> roots = new ArrayList<>();
        for (Map<String, Object> node : byId.values()) {
            String pid = str(node, "parentId");
            if (isRoot(pid)) {
                roots.add(node);
                continue;
            }
            Map<String, Object> parent = byId.get(pid);
            if (parent == null) {

                log.warn("菜单树孤儿行不上浮（父行 {} 不可用）: {} {}",
                        pid, str(node, "name"), str(node, "menuId"));
                continue;
            }
            ((List<Map<String, Object>>) parent.get("children")).add(node);
        }

        for (Map<String, Object> root : roots) {
            assignDomain(root, str(root, "code"));
        }
        sort(roots);
        return roots;
    }

    private Map<String, Object> toNode(Map<String, Object> m) {
        Map<String, Object> node = new LinkedHashMap<>();
        String id = str(m, "menuId");
        String name = str(m, "menuName");
        node.put("code", codeOf(name, id, isRoot(str(m, "parentId"))));
        node.put("name", name);
        node.put("menuId", id);
        node.put("parentId", str(m, "parentId"));
        node.put("url", str(m, "url"));
        node.put("icon", str(m, "icon"));
        node.put("type", str(m, "type"));
        node.put("disabled", Boolean.TRUE.equals(m.get("disabled")));
        node.put("orderNo", m.get("orderNo"));
        node.put("children", new ArrayList<Map<String, Object>>());
        return node;
    }

    private void assignDomain(Map<String, Object> node, String domain) {
        node.put("domainCode", domain);
        for (Map<String, Object> child : childrenOf(node)) {
            assignDomain(child, domain);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> childrenOf(Map<String, Object> node) {
        Object c = node.get("children");
        return c instanceof List ? (List<Map<String, Object>>) c : List.of();
    }

    private void sort(List<Map<String, Object>> nodes) {
        nodes.sort(Comparator.comparingInt(this::orderOf));
        for (Map<String, Object> n : nodes) {
            sort(childrenOf(n));
        }
    }

    private int orderOf(Map<String, Object> n) {
        Object o = n.get("orderNo");
        return o instanceof Number ? ((Number) o).intValue() : 0;
    }

    private boolean isRoot(String pid) {
        return pid == null || pid.isBlank() || "0".equals(pid) || "-1".equals(pid);
    }

    private String codeOf(String name, String id, boolean root) {
        if (root && TOP_CODE.containsKey(name)) {
            return TOP_CODE.get(name);
        }

        return id;
    }

    private static String str(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v == null ? "" : String.valueOf(v);
    }
}
