package com.l3water.mobile.sync;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.l3water.mobile.config.MobileRoutesProperties;

@Component
public class HttpSyncForwarder implements SyncPort {

    private static final Logger log = LoggerFactory.getLogger(HttpSyncForwarder.class);

    private static final int BATCH_CACHE_LIMIT = 512;

    private final RestTemplate rest;
    private final MobileRoutesProperties routes;
    private final Map<String, BatchResult> batchCache = new ConcurrentHashMap<>();

    public HttpSyncForwarder(@Qualifier("mobileRestTemplate") RestTemplate rest,
                             MobileRoutesProperties routes) {
        this.rest = rest;
        this.routes = routes;
    }

    @Override
    public BatchResult submit(String userId, String bearer, String batchNum, List<SyncItem> items) {

        BatchResult cached = batchCache.get(batchNum);
        Map<String, SyncResult> succeeded = new LinkedHashMap<>();
        if (cached != null) {
            for (SyncResult r : cached.results()) {
                if (r.ok()) {
                    succeeded.put(itemKey(r.taskId(), r.action()), r);
                }
            }
        }

        List<SyncResult> results = new ArrayList<>(items.size());
        int success = 0;
        int forwarded = 0;

        for (SyncItem item : items) {
            SyncResult prior = succeeded.get(itemKey(item.taskId(), item.action()));
            if (prior != null) {
                results.add(prior);
                success++;
                continue;
            }
            SyncResult r = forward(userId, bearer, item);
            results.add(r);
            if (r.ok()) {
                success++;
            }
            forwarded++;
        }

        BatchResult result = new BatchResult(batchNum, items.size(), success,
                items.size() - success, forwarded == 0, results);

        if (forwarded > 0) {
            if (batchCache.size() >= BATCH_CACHE_LIMIT) {
                batchCache.clear();
            }
            batchCache.put(batchNum, result);
        }
        return result;
    }

    private static String itemKey(String taskId, String action) {
        return taskId + "/" + (action == null ? "" : action.toLowerCase(java.util.Locale.ROOT));
    }

    private SyncResult forward(String userId, String bearer, SyncItem item) {
        MobileRoutesProperties.Route route = routes.route(item.taskType());
        if (route == null) {

            return SyncResult.fail(item.taskId(), item.action(), "MOBILE_UNSUPPORTED",
                    "taskType=" + item.taskType() + " 尚未接入批量上送", "unsupported");
        }

        String action = item.action();
        if ("refuse".equalsIgnoreCase(action) && !route.hasRefuse()) {

            return SyncResult.fail(item.taskId(), action, "MOBILE_UNSUPPORTED",
                    "taskType=" + item.taskType() + " 未接入拒单", "unsupported");
        }
        String url = route.urlFor(action);

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        if (item.payload() != null) {
            item.payload().forEach((k, v) -> {
                if (k != null && v != null) form.add(k, String.valueOf(v));
            });
        }

        form.set("operating", action);
        if (!form.containsKey("taskId")) {
            form.set("taskId", item.taskId());
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        if (bearer != null && !bearer.isBlank()) {
            headers.set(HttpHeaders.AUTHORIZATION, bearer);
        }

        try {
            ResponseEntity<Map> resp = rest.postForEntity(url, new HttpEntity<>(form, headers), Map.class);
            Map<?, ?> result = resp.getBody();

            if (resp.getStatusCode().is2xxSuccessful() && isSuccessPayload(result)) {
                return SyncResult.ok(item.taskId(), item.action());
            }
            String msg = extractMessage(result);
            return SyncResult.fail(item.taskId(), item.action(), "UPSTREAM_REJECTED",
                    msg.isEmpty() ? "下游返回失败" : msg, "upstream");

        } catch (RestClientException e) {
            log.warn("批量上送转发失败 taskType={} taskId={} url={} : {}",
                    item.taskType(), item.taskId(), url, e.getMessage());
            return SyncResult.fail(item.taskId(), item.action(), "UPSTREAM_UNREACHABLE",
                    "下游不可达：" + e.getMessage(), "network");
        }
    }

    private static boolean isSuccessPayload(Map<?, ?> body) {
        if (body == null || body.isEmpty()) {
            return true;
        }
        Object code = body.get("code");
        if (code != null) {
            return "0".equals(String.valueOf(code)) || "200".equals(String.valueOf(code));
        }
        Object result = body.get("result");
        if (result != null) {
            String s = String.valueOf(result).trim().toLowerCase();
            return "success".equals(s) || "true".equals(s) || "ok".equals(s) || "0".equals(s);
        }
        return true;
    }

    private static String extractMessage(Map<?, ?> body) {
        if (body == null) {
            return "";
        }
        for (String key : new String[] {"msg", "message", "errMsg"}) {
            Object v = body.get(key);
            if (v != null && !String.valueOf(v).isBlank()) {
                return String.valueOf(v);
            }
        }
        return "";
    }
}
