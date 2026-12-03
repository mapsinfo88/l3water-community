package com.l3water.authportal.web;

import com.l3water.authportal.auth.CodeEnvelope;
import com.l3water.authportal.auth.JdbcUserAuthService;
import com.l3water.authportal.auth.JwtService;
import com.l3water.authportal.auth.LoginAuditService;
import com.l3water.authportal.auth.UserAuthService;
import com.l3water.authportal.bridge.BpmTaskClient;
import com.l3water.authportal.bridge.SystemMenuClient;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class AuthController {

    private final JwtService jwt;
    private final UserAuthService users;
    private final SystemMenuClient menuClient;
    private final BpmTaskClient bpmTaskClient;
    private final LoginAuditService audit;

    public AuthController(JwtService jwt, UserAuthService users, SystemMenuClient menuClient,
                         BpmTaskClient bpmTaskClient, LoginAuditService audit) {
        this.jwt = jwt;
        this.users = users;
        this.menuClient = menuClient;
        this.bpmTaskClient = bpmTaskClient;
        this.audit = audit;
    }

    private boolean isBreakGlassAdmin(String userName) {
        if (userName == null) return false;
        return "Administrator".equalsIgnoreCase(userName) || "admin".equalsIgnoreCase(userName);
    }

    @PostMapping(value = "/auth/login/doLogin", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> doLogin(@RequestParam(required = false) String username,
                                       @RequestParam(required = false) String userpwd,
                                       HttpServletRequest req) {
        String ip = clientIp(req);
        String ua = req.getHeader("User-Agent");

        if (username == null || username.isBlank() || userpwd == null || userpwd.isBlank()) {
            audit.onFailure(username, null, "用户名或口令为空", false, ip, ua);
            return ResponseEntity.ok(CodeEnvelope.failed("登录失败,用户名密码有误!").toMap());
        }

        long remain = audit.lockRemainingSeconds(username);
        if (remain > 0) {
            long minutes = Math.max(1, (remain + 59) / 60);
            audit.onRejected(username, "账号已锁定（剩余 " + minutes + " 分钟）", ip, ua);
            return ResponseEntity.ok(CodeEnvelope.failed(
                    "账号已锁定，请 " + minutes + " 分钟后再试").toMap());
        }

        UserAuthService.LoginResult result = users.authenticate(username, userpwd);
        if (!result.ok()) {
            String reason = result.reason() == null ? "" : result.reason();

            if (reason.startsWith("口令已过期")) {
                audit.onRejected(username, reason, ip, ua);
                return ResponseEntity.ok(CodeEnvelope.failed(
                        "口令已过期，请联系管理员重置").toMap());
            }

            audit.onFailure(username, null, reason, result.userExists(), ip, ua);
            return ResponseEntity.ok(CodeEnvelope.failed("登录失败,用户名密码有误!").toMap());
        }

        Map<String, String> user = result.user();

        List<String> permissions;
        if (isBreakGlassAdmin(user.get("userName"))) {
            permissions = List.of("*:*:*");
        } else {
            String lookupToken = jwt.issueForMenuLookup(user.get("id"), user.get("userName"));
            try {
                permissions = menuClient.collectMenuNamesStrict("Bearer " + lookupToken);
            } catch (RuntimeException e) {
                audit.onRejected(user.get("userName"), "菜单权限服务不可用，拒绝登录", ip, ua);
                return ResponseEntity.ok(CodeEnvelope.failed(
                        "系统权限服务暂不可用，请联系管理员").toMap());
            } finally {

                jwt.revoke(lookupToken);
            }
        }
        String token = jwt.issue(user.get("id"), user.get("userName"), permissions);

        Map<String, Object> claims = jwt.parse(token);
        String jti = claims == null || claims.get("jti") == null ? null : String.valueOf(claims.get("jti"));
        long expiresAt = claims != null && claims.get("exp") instanceof Number n
                ? n.longValue() : System.currentTimeMillis() / 1000 + jwt.getTtlSeconds();
        audit.onSuccess(user.get("userName"), user.get("id"), jti, expiresAt, ip, ua);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", token);
        data.put("tokenType", "Bearer");
        data.put("expiresIn", jwt.getTtlSeconds());
        Map<String, Object> u = new LinkedHashMap<>();
        u.put("id", user.get("id"));
        u.put("userName", user.get("userName"));
        data.put("user", u);
        data.put("permissions", permissions);
        return ResponseEntity.ok(CodeEnvelope.success(data).toMap());
    }

    @PostMapping(value = "/auth/login/doLogOut", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> doLogOut(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        String token = bearerOf(authorization);

        Map<String, Object> claims = jwt.parse(token);
        if (claims != null && claims.get("jti") != null) {
            audit.onLogout(String.valueOf(claims.get("jti")));
        }
        jwt.revoke(token);
        return ResponseEntity.ok(CodeEnvelope.success(null).toMap());
    }

    @GetMapping(value = "/auth/session/info", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> sessionInfo(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Map<String, Object> claims = jwt.parse(bearerOf(authorization));
        if (claims == null) {

            return unauthorized();
        }
        if (claims.get("jti") != null) {
            audit.touch(String.valueOf(claims.get("jti")));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        Map<String, Object> u = new LinkedHashMap<>();
        u.put("id", claims.get("sub"));
        u.put("userName", claims.get("name"));
        data.put("user", u);

        Map<String, Object> dhcc = new LinkedHashMap<>();
        dhcc.put("userId", claims.get("sub"));
        dhcc.put("menuLoaded", false);
        data.put("dhccUser", dhcc);
        return ResponseEntity.ok(CodeEnvelope.success(data).toMap());
    }

    @GetMapping(value = "/auth/menu/list", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> menuList(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        if (jwt.parse(bearerOf(authorization)) == null) {
            return unauthorized();
        }

        List<?> tree = menuClient.fetchMenuTree(authorization);
        return ResponseEntity.ok(CodeEnvelope.success(tree).toMap());
    }

    @GetMapping(value = "/auth/todo/list", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> todoList(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Map<String, Object> claims = jwt.parse(bearerOf(authorization));
        if (claims == null) {
            return unauthorized();
        }

        String sub = claims.get("sub") == null ? null : String.valueOf(claims.get("sub"));
        List<?> todos = bpmTaskClient.fetchTodos(authorization, sub);
        return ResponseEntity.ok(CodeEnvelope.success(todos).toMap());
    }

    @GetMapping(value = "/auth/alarm/todo/list", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> alarmTodoList(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Map<String, Object> claims = jwt.parse(bearerOf(authorization));
        if (claims == null) {
            return unauthorized();
        }

        String sub = claims.get("sub") == null ? null : String.valueOf(claims.get("sub"));
        List<?> todos = bpmTaskClient.fetchTodos(authorization, sub);
        return ResponseEntity.ok(CodeEnvelope.success(todos).toMap());
    }

    @GetMapping(value = "/auth/_routes", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> routes() {
        List<Map<String, Object>> routes = new java.util.ArrayList<>();
        routes.add(route("POST", "/vdms/auth/login/doLogin", "username,userpwd", "anonymous"));
        routes.add(route("POST", "/vdms/auth/login/doLogOut", "Bearer", "session"));
        routes.add(route("GET", "/vdms/auth/session/info", "Bearer", "session"));
        routes.add(route("GET", "/vdms/auth/menu/list", "Bearer", "session"));
        routes.add(route("GET", "/vdms/auth/todo/list", "Bearer", "session"));
        routes.add(route("GET", "/vdms/auth/alarm/todo/list", "Bearer", "session"));
        return ResponseEntity.ok(CodeEnvelope.success(routes).toMap());
    }

    private static Map<String, Object> route(String method, String path, String params, String identity) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("method", method);
        m.put("path", path);
        m.put("params", params);
        m.put("identity", identity);
        return m;
    }

    @GetMapping(value = "/auth/_selftest", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> selftest() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", "auth-portal-service");
        data.put("users", users instanceof JdbcUserAuthService ? "jdbc-sjspipe" : "in-memory");
        data.put("revokeStore", jwt.revocationStoreName());
        data.put("crossServiceRevocation", !"in-process".equals(jwt.revocationStoreName()));
        data.put("time", java.time.LocalDateTime.now().toString());
        return ResponseEntity.ok(CodeEnvelope.success(data).toMap());
    }

    private static ResponseEntity<Map<String, Object>> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(CodeEnvelope.failed("未登录或会话已过期").toMap());
    }

    private static String bearerOf(String authorization) {
        if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return authorization.substring(7).trim();
        }
        return authorization;
    }

    private static String clientIp(HttpServletRequest req) {
        if (req == null) {
            return null;
        }
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            String first = xff.split(",")[0].trim();
            if (!first.isEmpty()) {
                return first;
            }
        }
        String real = req.getHeader("X-Real-IP");
        if (real != null && !real.isBlank()) {
            return real.trim();
        }
        return req.getRemoteAddr();
    }
}
