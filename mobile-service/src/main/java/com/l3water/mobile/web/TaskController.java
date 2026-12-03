package com.l3water.mobile.web;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.mobile.task.JdbcTaskQuery;
import com.l3water.mobile.task.TaskQueryPort;
import com.l3water.mobile.task.TaskScope;

@RestController
public class TaskController {

    private final TaskQueryPort query;
    private final int maxSize;
    private final int defaultSize;

    public TaskController(TaskQueryPort query,
                          @Value("${mobile.page.max-size:100}") int maxSize,
                          @Value("${mobile.page.default-size:20}") int defaultSize) {
        this.query = query;
        this.maxSize = maxSize;
        this.defaultSize = defaultSize;
    }

    @GetMapping({"/mobile/tasks", "/mobile/tasks.do", "/mobile/tasks.mvc"})
    public Map<String, Object> tasks(
            @RequestAttribute(name = BearerAuthFilter.ATTR_USER, required = false) String userId,
            @RequestParam(name = "scope", required = false) String scope,
            @RequestParam(name = "taskType", required = false) String taskType,
            @RequestParam(name = "since", required = false) Long since,
            @RequestParam(name = "sendFrom", required = false) Long sendFrom,
            @RequestParam(name = "sendTo", required = false) Long sendTo,
            @RequestParam(name = "finishFrom", required = false) Long finishFrom,
            @RequestParam(name = "finishTo", required = false) Long finishTo,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "size", required = false) Integer size,
            @RequestParam(name = "sort", required = false) String sort) {

        if (userId == null || userId.isBlank()) {

            return CodeEnvelope.failed("未获取到登录用户").toMap();
        }

        int p = Math.max(page, 1);
        int s = size == null ? defaultSize : size;
        s = Math.min(Math.max(s, 1), maxSize);

        List<String> types = parseTypes(taskType);

        TaskQueryPort.PageResult<?> result;
        if (!query.available()) {

            result = new TaskQueryPort.PageResult<>(0L, p, s, List.of());
        } else {
            if (finishFrom != null && finishTo != null && finishFrom > finishTo) {
                throw new IllegalArgumentException("finishFrom 不能晚于 finishTo");
            }
            if (sendFrom != null && sendTo != null && sendFrom > sendTo) {
                throw new IllegalArgumentException("sendFrom 不能晚于 sendTo");
            }
            String kw = keyword == null ? null : keyword.trim();
            if (kw != null && kw.length() > 50) {
                throw new IllegalArgumentException("keyword 不能超过 50 字");
            }
            result = query.query(new TaskQueryPort.TaskQuery(
                    userId, TaskScope.of(scope), types, since, sendFrom, sendTo,
                    finishFrom, finishTo,
                    (kw == null || kw.isEmpty()) ? null : kw, p, s, sort));
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", result.total());
        data.put("page", result.page());
        data.put("size", result.size());
        data.put("serverTime", System.currentTimeMillis());
        data.put("list", result.list());

        return CodeEnvelope.success(data).toMap();
    }

    private static List<String> parseTypes(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<String> types = Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        List<String> supported = JdbcTaskQuery.supportedTaskTypes();
        for (String t : types) {
            if (!supported.contains(t)) {
                throw new IllegalArgumentException(
                        "taskType 取值非法：" + t + "（可选 " + String.join("/", supported) + "）");
            }
        }
        return types;
    }
}
