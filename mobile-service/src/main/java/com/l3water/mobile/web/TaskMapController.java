package com.l3water.mobile.web;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.l3water.mobile.config.MobileRoutesProperties;
import com.l3water.mobile.task.RoutingMapScope;
import com.l3water.mobile.task.TaskMapInfo;
import com.l3water.mobile.task.TaskQueryPort;

@RestController
public class TaskMapController {

    private static final Logger log = LoggerFactory.getLogger(TaskMapController.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String SIGN_IN_PATH = "/routing/signIn_routing";

    private final TaskQueryPort query;
    private final RestTemplate rest;
    private final MobileRoutesProperties routes;

    public TaskMapController(TaskQueryPort query,
                             @Qualifier("mobileRestTemplate") RestTemplate rest,
                             MobileRoutesProperties routes) {
        this.query = query;
        this.rest = rest;
        this.routes = routes;
    }

    @GetMapping({"/mobile/tasks/{taskId}/map", "/mobile/tasks/{taskId}/map.do",
            "/mobile/tasks/{taskId}/map.mvc"})
    public Map<String, Object> mapInfo(
            @PathVariable("taskId") String taskId,
            @RequestAttribute(name = BearerAuthFilter.ATTR_USER, required = false) String userId) {

        if (isBlank(userId)) {
            return CodeEnvelope.failed("未获取到登录用户").toMap();
        }
        TaskMapInfo info = query.mapInfo(taskId);
        if (info == null) {
            return CodeEnvelope.failed("任务不存在或已删除").toMap();
        }
        if (!userId.equals(info.operator())) {
            return CodeEnvelope.failed("该任务未派给您，无权查看").toMap();
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("taskType", info.taskType());
        data.put("taskId", info.taskId());
        data.put("code", info.code());
        data.put("planId", info.planId());
        data.put("execState", info.execState());
        data.put("arrangeTime", info.arrangeTime());
        data.put("taskStartTime", info.taskStartTime());
        data.put("taskEndTime", info.taskEndTime());
        data.put("planBeginTime", info.planBeginTime());
        data.put("planEndTime", info.planEndTime());
        data.put("routingArea", info.routingArea());
        data.put("routingLine", info.routingLine());
        data.put("signedCount", info.signedCount());
        data.put("totalCount", info.totalCount());

        data.put("mapScope", info.mapScope());

        return CodeEnvelope.success(data).toMap();
    }

    @PostMapping({"/mobile/tasks/{taskId}/signIn", "/mobile/tasks/{taskId}/signIn.do",
            "/mobile/tasks/{taskId}/signIn.mvc"})
    public Map<String, Object> signIn(
            @PathVariable("taskId") String taskId,
            @RequestAttribute(name = BearerAuthFilter.ATTR_USER, required = false) String userId,
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String bearer) {

        if (isBlank(userId)) {
            return CodeEnvelope.failed("未获取到登录用户").toMap();
        }
        TaskMapInfo info = query.mapInfo(taskId);
        if (info == null) {
            return CodeEnvelope.failed("任务不存在或已删除").toMap();
        }
        if (!userId.equals(info.operator())) {
            return CodeEnvelope.failed("该任务未派给您，无权签到").toMap();
        }
        if (isBlank(info.planId())) {
            return CodeEnvelope.failed("该巡检工单未关联巡检计划，无法签到").toMap();
        }
        if (info.totalCount() <= 0) {
            return CodeEnvelope.failed("该巡检计划未绘制巡检路线，无法签到").toMap();
        }

        String now = LocalDateTime.now().format(TIME);
        RoutingMapScope.Marked marked = RoutingMapScope.markNext(info.mapScope(), now);
        if (marked == null) {
            return CodeEnvelope.failed("本次巡检路线已全部签到").toMap();
        }

        String base = routes.getUpstream().get("routing");
        if (isBlank(base)) {
            return CodeEnvelope.failed("巡检域未配置，无法签到").toMap();
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.set("routingPlanID", info.planId());
        form.set("mapScope_Json", marked.json());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        if (!isBlank(bearer)) {
            headers.set(HttpHeaders.AUTHORIZATION, bearer);
        }
        try {
            @SuppressWarnings("rawtypes")
            Map body = rest.postForObject(base + SIGN_IN_PATH, new HttpEntity<>(form, headers), Map.class);
            if (!isUpstreamOk(body)) {
                String msg = upstreamMessage(body);
                return CodeEnvelope.failed(msg.isEmpty() ? "签到失败" : msg).toMap();
            }
        } catch (RestClientException e) {

            log.warn("巡检签到转发失败 taskId={} planId={} : {}", taskId, info.planId(), e.getMessage());
            return CodeEnvelope.failed("签到未提交成功：巡检服务不可达").toMap();
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("signedCount", marked.signed());
        data.put("totalCount", marked.total());
        data.put("index", marked.index());
        data.put("signInTime", now);
        data.put("mapScope", marked.json());
        return CodeEnvelope.success(data).toMap();
    }

    private static boolean isUpstreamOk(@SuppressWarnings("rawtypes") Map body) {
        if (body == null || body.isEmpty()) {
            return true;
        }
        Object code = body.get("code");
        if (code != null) {
            return "0".equals(String.valueOf(code));
        }
        Object result = body.get("result");
        if (result != null) {
            String s = String.valueOf(result).trim().toLowerCase();
            return "success".equals(s) || "true".equals(s) || "ok".equals(s);
        }
        return true;
    }

    private static String upstreamMessage(@SuppressWarnings("rawtypes") Map body) {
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

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
