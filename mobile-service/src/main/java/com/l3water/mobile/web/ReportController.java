package com.l3water.mobile.web;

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
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.l3water.mobile.config.MobileRoutesProperties;
import com.l3water.mobile.report.ReportPolicy;
import com.l3water.mobile.report.ReportType;
import com.l3water.mobile.user.UserProfile;
import com.l3water.mobile.user.UserProfilePort;

@RestController
public class ReportController {

    private static final Logger log = LoggerFactory.getLogger(ReportController.class);

    private static final int BATCH_CACHE_LIMIT = 512;

    private final RestTemplate rest;
    private final MobileRoutesProperties routes;
    private final UserProfilePort profiles;
    private final Map<String, ReportResult> submitted = new ConcurrentHashMap<>();

    public ReportController(@Qualifier("mobileRestTemplate") RestTemplate rest,
                            MobileRoutesProperties routes,
                            UserProfilePort profiles) {
        this.rest = rest;
        this.routes = routes;
        this.profiles = profiles;
    }

    @PostMapping({"/mobile/reports", "/mobile/reports.do", "/mobile/reports.mvc"})
    public Map<String, Object> submit(
            @RequestAttribute(name = BearerAuthFilter.ATTR_USER, required = false) String userId,
            @RequestHeader(name = "Authorization", required = false) String bearer,
            @RequestBody ReportRequest request) {

        if (userId == null || userId.isBlank()) {
            return CodeEnvelope.failed("未获取到登录用户").toMap();
        }
        if (request == null) {
            return CodeEnvelope.failed("请求体不能为空").toMap();
        }
        ReportType type = ReportType.of(request.reportType());
        if (type == null) {
            return CodeEnvelope.failed("reportType 取值非法（可选 inspect/leak/maintain）").toMap();
        }

        UserProfile profile = profiles.available() ? profiles.find(userId).orElse(null) : null;
        List<ReportType> allowed = ReportPolicy.allowedFor(
                profile == null ? null : profile.postName(),
                profile == null ? null : profile.deptName(),
                profile == null ? null : profile.roles());
        if (!allowed.contains(type)) {
            return CodeEnvelope.failed(ReportPolicy.rejectMessage(
                    profile == null ? null : profile.postName(), allowed)).toMap();
        }

        if (isBlank(request.eventDes())) {
            return CodeEnvelope.failed("事件描述不能为空").toMap();
        }
        if (request.eventDes().length() > 500) {
            return CodeEnvelope.failed("事件描述不能超过 500 字").toMap();
        }
        boolean hasPhotos = !isBlank(request.fileNames());
        boolean hasVideos = !isBlank(request.videoFileNames());
        if (!hasPhotos && !hasVideos) {
            return CodeEnvelope.failed("至少需要一张现场照片或一段现场视频").toMap();
        }
        if (isBlank(request.batchNum()) || !request.batchNum().matches("[0-9A-Za-z_-]{1,40}")) {
            return CodeEnvelope.failed("batchNum 只允许字母/数字/下划线/中划线且不超过 40 位").toMap();
        }
        if ((request.lon() == null) != (request.lat() == null)) {
            return CodeEnvelope.failed("经纬度必须同时提供").toMap();
        }
        if (request.lon() != null
                && (request.lon() < -180 || request.lon() > 180
                    || request.lat() < -90 || request.lat() > 90)) {
            return CodeEnvelope.failed("经纬度超出有效范围").toMap();
        }

        String cacheKey = userId + "|" + request.batchNum();
        ReportResult cached = submitted.get(cacheKey);
        if (cached != null) {
            return success(cached, true);
        }

        String base = routes.getUpstream().get("dispatch");
        if (base == null || base.isBlank()) {
            return CodeEnvelope.failed("dispatch 域未配置，无法上报").toMap();
        }
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.set("eventDes", request.eventDes().trim());
        if (!isBlank(request.eventAddr())) {
            form.set("eventAddr", request.eventAddr().trim());
        }
        if (request.lon() != null) {
            form.set("eventAddrX", String.valueOf(request.lon()));
            form.set("eventAddrY", String.valueOf(request.lat()));
        }
        form.set("batchNum", request.batchNum());
        form.set("userId", userId);
        if (hasPhotos) {
            form.set("fileNames", request.fileNames().trim());
        }
        if (hasVideos) {
            form.set("videoFileNames", request.videoFileNames().trim());
        }
        form.set("sourceId", type.sourceId());
        form.set("eventReason", type.eventReason());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        if (bearer != null && !bearer.isBlank()) {
            headers.set(HttpHeaders.AUTHORIZATION, bearer);
        }

        try {
            ResponseEntity<Map> resp = rest.postForEntity(
                    base + "/event/reportEvent", new HttpEntity<>(form, headers), Map.class);
            Map<?, ?> body = resp.getBody();
            if (resp.getStatusCode().is2xxSuccessful() && isSuccessPayload(body)) {
                ReportResult ok = new ReportResult(request.batchNum(), type);
                if (submitted.size() >= BATCH_CACHE_LIMIT) {
                    submitted.clear();
                }
                submitted.put(cacheKey, ok);
                return success(ok, false);
            }
            return CodeEnvelope.failed("上报被拒绝：" + extractMessage(body)).toMap();
        } catch (RestClientException e) {
            log.warn("移动端上报转发失败 batchNum={} type={} : {}",
                    request.batchNum(), type.code(), e.getMessage());
            return CodeEnvelope.failed("上报服务暂不可用，请稍后重试").toMap();
        }
    }

    private static Map<String, Object> success(ReportResult r, boolean duplicate) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("batchNum", r.batchNum());
        data.put("reportType", r.type().code());
        data.put("reportTypeName", r.type().label());
        data.put("duplicate", duplicate);
        Map<String, Object> m = CodeEnvelope.success(data).toMap();
        return m;
    }

    private static boolean isSuccessPayload(Map<?, ?> body) {
        if (body == null || body.isEmpty()) {
            return false;
        }
        Object result = body.get("result");
        if (result != null) {
            return "success".equalsIgnoreCase(String.valueOf(result).trim());
        }
        Object code = body.get("code");
        return code != null && "0".equals(String.valueOf(code));
    }

    private static String extractMessage(Map<?, ?> body) {
        if (body == null) {
            return "下游未返回原因";
        }
        for (String key : new String[] {"message", "msg"}) {
            Object v = body.get(key);
            if (v != null && !String.valueOf(v).isBlank()) {
                return String.valueOf(v);
            }
        }
        return "下游未返回原因";
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public record ReportRequest(
            String reportType,
            String eventDes,
            String eventAddr,
            Double lon,
            Double lat,
            String batchNum,
            String fileNames,
            String videoFileNames
    ) {

        public ReportRequest(String reportType, String eventDes, String eventAddr,
                             Double lon, Double lat, String batchNum, String fileNames) {
            this(reportType, eventDes, eventAddr, lon, lat, batchNum, fileNames, null);
        }
    }

    private record ReportResult(String batchNum, ReportType type) {
    }
}
