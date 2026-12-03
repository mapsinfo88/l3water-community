package com.l3water.mobile.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.mobile.config.MobileRoutesProperties;
import com.l3water.mobile.sync.SyncItem;
import com.l3water.mobile.sync.SyncPort;

@RestController
public class SyncController {

    private final SyncPort sync;
    private final MobileRoutesProperties routes;

    public SyncController(SyncPort sync, MobileRoutesProperties routes) {
        this.sync = sync;
        this.routes = routes;
    }

    @PostMapping({"/mobile/sync/submit", "/mobile/sync/submit.do", "/mobile/sync/submit.mvc"})
    public Map<String, Object> submit(
            @RequestAttribute(name = BearerAuthFilter.ATTR_USER, required = false) String userId,
            @RequestHeader(name = "Authorization", required = false) String bearer,
            @RequestBody SyncRequest request) {

        if (userId == null || userId.isBlank()) {
            return CodeEnvelope.failed("未获取到登录用户").toMap();
        }
        if (request == null || request.batchNum() == null || request.batchNum().isBlank()) {
            return CodeEnvelope.failed("batchNum 不能为空（客户端生成 UUID，用于幂等）").toMap();
        }
        List<SyncItem> items = request.items();
        if (items == null || items.isEmpty()) {
            return CodeEnvelope.failed("items 不能为空").toMap();
        }
        int max = routes.getMaxBatchItems() <= 0 ? 100 : routes.getMaxBatchItems();
        if (items.size() > max) {
            return CodeEnvelope.failed("单批最多 " + max + " 条，本次 " + items.size()
                    + " 条，请拆分为多批提交").toMap();
        }
        for (SyncItem item : items) {
            if (item.taskId() == null || item.taskId().isBlank()) {
                return CodeEnvelope.failed("items 中存在 taskId 为空的条目").toMap();
            }
            if (item.action() == null || item.action().isBlank()) {
                return CodeEnvelope.failed("taskId=" + item.taskId() + " 缺少 action").toMap();
            }
        }

        SyncPort.BatchResult r = sync.submit(userId, bearer, request.batchNum(), items);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("batchNum", r.batchNum());
        data.put("total", r.total());
        data.put("success", r.success());
        data.put("failed", r.failed());
        data.put("duplicate", r.duplicate());
        data.put("serverTime", System.currentTimeMillis());
        data.put("results", r.results());

        return CodeEnvelope.success(data).toMap();
    }

    public record SyncRequest(String batchNum, List<SyncItem> items) {
    }
}
