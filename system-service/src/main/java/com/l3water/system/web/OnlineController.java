package com.l3water.system.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class OnlineController {

    private final ObjectProvider<JdbcTemplate> jdbcProvider;

    public OnlineController(@Qualifier("systemJdbcTemplate") ObjectProvider<JdbcTemplate> jdbcProvider) {
        this.jdbcProvider = jdbcProvider;
    }

    @GetMapping("/system/online/list")
    public Map<String, Object> list(@RequestParam(required = false) String username) {
        JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        if (jdbc == null) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("total", 0);
            empty.put("list", List.of());
            return empty;
        }
        StringBuilder where = new StringBuilder(
                " WHERE STATUS = '1' AND (EXPIRES_AT IS NULL OR EXPIRES_AT > UNIX_TIMESTAMP())");
        List<Object> args = new ArrayList<>();
        if (username != null && !username.isBlank()) {
            where.append(" AND USERNAME LIKE ?");
            args.add("%" + username.trim() + "%");
        }
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_online_session" + where, Integer.class, args.toArray());
        List<Map<String, Object>> list = jdbc.queryForList(
                "SELECT ID AS id, USER_ID AS userId, USERNAME AS username,"
                        + " DATE_FORMAT(LOGIN_TIME,'%Y-%m-%d %H:%i:%s') AS loginTime,"
                        + " DATE_FORMAT(LAST_SEEN,'%Y-%m-%d %H:%i:%s') AS lastSeen,"
                        + " IP AS ip, USER_AGENT AS userAgent"
                        + " FROM sys_online_session" + where
                        + " ORDER BY LOGIN_TIME DESC",
                args.toArray());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("total", total == null ? 0 : total);
        m.put("list", list);
        return m;
    }

    @PostMapping("/system/online/kick")
    public ResponseEntity<Map<String, Object>> kick(@RequestParam String sessionId,
                                                    HttpServletRequest req) {
        JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        if (jdbc == null) {
            return ResponseEntity.ok(fail("当前未接数据库，无法强制下线"));
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT ID, USERNAME, JTI, EXPIRES_AT, STATUS FROM sys_online_session WHERE ID = ?",
                sessionId);
        if (rows.isEmpty()) {
            return ResponseEntity.ok(fail("会话不存在！"));
        }
        Map<String, Object> row = rows.get(0);
        String jti = row.get("JTI") == null ? null : String.valueOf(row.get("JTI"));
        Object expObj = row.get("EXPIRES_AT");
        long expiresAt = expObj instanceof Number n ? n.longValue()
                : System.currentTimeMillis() / 1000;
        String operator = req.getAttribute("l3.userName") == null
                ? "system" : String.valueOf(req.getAttribute("l3.userName"));

        try {
            jdbc.update("UPDATE sys_online_session SET STATUS = '0', LAST_SEEN = NOW(), KICKED_BY = ?"
                    + " WHERE ID = ?", operator, sessionId);

            if (jti != null && !jti.isBlank()) {
                jdbc.update("INSERT INTO sys_token_revoke (jti, revoked_at, expires_at)"
                        + " VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE revoked_at = VALUES(revoked_at)",
                        jti, System.currentTimeMillis() / 1000, expiresAt);
            }
        } catch (RuntimeException e) {
            return ResponseEntity.ok(fail("强制下线失败：" + e.getMessage()));
        }
        Map<String, Object> ok = new LinkedHashMap<>();
        ok.put("result", "success");
        return ResponseEntity.ok(ok);
    }

    private static Map<String, Object> fail(String msg) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("result", "fail");
        m.put("message", msg);
        return m;
    }
}
