package com.l3water.system.web;

import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class OperationLogInterceptor implements HandlerInterceptor {

    private static final String START_ATTR = "l3.oplog.start";

    private final ObjectProvider<JdbcTemplate> jdbcProvider;

    public OperationLogInterceptor(
            @Qualifier("systemJdbcTemplate") ObjectProvider<JdbcTemplate> jdbcProvider) {
        this.jdbcProvider = jdbcProvider;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("POST".equalsIgnoreCase(request.getMethod())) {
            request.setAttribute(START_ATTR, System.currentTimeMillis());
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        Object startObj = request.getAttribute(START_ATTR);
        if (startObj == null) {
            return;
        }
        JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        if (jdbc == null) {
            return;
        }
        String uri = request.getRequestURI();
        String[] seg = uri.split("/");

        int sysIdx = -1;
        for (int i = 0; i < seg.length; i++) {
            if ("system".equals(seg[i])) {
                sysIdx = i;
                break;
            }
        }
        String moduleKey = sysIdx >= 0 && sysIdx + 1 < seg.length ? seg[sysIdx + 1] : "";
        String action = sysIdx >= 0 && sysIdx + 2 < seg.length ? seg[sysIdx + 2] : "";
        if ("log".equals(moduleKey) || "online".equals(moduleKey)) {

            if (!"kick".equals(action)) {
                return;
            }
        }
        int status = response.getStatus();
        long cost = System.currentTimeMillis() - ((Long) startObj);
        try {
            jdbc.update("INSERT INTO sys_operation_log"
                            + " (ID, USER_ID, USERNAME, OPER_TIME, MODULE, ACTION, TARGET, METHOD, URI,"
                            + "  IP, RESULT, STATUS_CODE, COST_MS)"
                            + " VALUES (?, ?, ?, NOW(), ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    java.util.UUID.randomUUID().toString(),
                    str(request.getAttribute("l3.user")),
                    str(request.getAttribute("l3.userName")),
                    moduleName(moduleKey),
                    action,
                    safeTarget(request),
                    request.getMethod(),
                    truncate(uri, 300),
                    truncate(clientIp(request), 64),
                    status < 400 ? "success" : "fail",
                    status,
                    (int) Math.min(cost, Integer.MAX_VALUE));
        } catch (RuntimeException ignored) {

        }
    }

    private static boolean sensitive(String key) {
        if (key == null) {
            return true;
        }
        String k = key.toLowerCase();
        return k.contains("pwd") || k.contains("password") || k.contains("secret") || k.contains("token");
    }

    private static String safeTarget(HttpServletRequest request) {
        Map<String, String[]> params = request.getParameterMap();
        if (params == null || params.isEmpty()) {
            return truncate(request.getQueryString(), 200);
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String[]> e : params.entrySet()) {
            if (sensitive(e.getKey())) {
                continue;
            }
            String[] vals = e.getValue();
            String v = vals == null || vals.length == 0 ? "" : vals[0];
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(e.getKey()).append('=').append(v);
            if (sb.length() > 200) {
                break;
            }
        }
        return truncate(sb.toString(), 200);
    }

    private static String moduleName(String key) {
        return switch (key) {
            case "user" -> "人员";
            case "dept" -> "部门";
            case "menu" -> "菜单";
            case "group" -> "权限组";
            case "role" -> "角色";
            case "post" -> "岗位";
            case "dict" -> "数据字典";
            case "config" -> "系统参数";
            case "profile" -> "个人资料";
            case "alarmSetting", "alarm-setting" -> "报警设置";
            case "online" -> "在线用户";
            default -> key;
        };
    }

    private static String clientIp(HttpServletRequest req) {
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String real = req.getHeader("X-Real-IP");
        if (real != null && !real.isBlank()) {
            return real.trim();
        }
        return req.getRemoteAddr();
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
