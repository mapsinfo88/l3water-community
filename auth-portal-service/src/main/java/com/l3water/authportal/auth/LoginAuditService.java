package com.l3water.authportal.auth;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class LoginAuditService {

    private final ObjectProvider<JdbcTemplate> jdbcProvider;
    private final int maxFailures;
    private final int lockMinutes;

    public LoginAuditService(
            @Qualifier("authJdbcTemplate") ObjectProvider<JdbcTemplate> jdbcProvider,
            @Value("${auth.login.max-failures:5}") int maxFailures,
            @Value("${auth.login.lock-minutes:15}") int lockMinutes) {
        this.jdbcProvider = jdbcProvider;
        this.maxFailures = maxFailures <= 0 ? 5 : maxFailures;
        this.lockMinutes = lockMinutes <= 0 ? 15 : lockMinutes;
    }

    private JdbcTemplate jdbc() {
        return jdbcProvider.getIfAvailable();
    }

    public long lockRemainingSeconds(String username) {
        JdbcTemplate jdbc = jdbc();
        if (jdbc == null || username == null || username.isBlank()) {
            return 0;
        }
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT LOCK_UNTIL, NOW() AS NOW_TS FROM sys_login_attempt WHERE USERNAME = ?",
                    username);
            if (rows.isEmpty()) {
                return 0;
            }
            Object until = rows.get(0).get("LOCK_UNTIL");
            if (until == null) {
                return 0;
            }
            long remain = jdbc.queryForObject(
                    "SELECT TIMESTAMPDIFF(SECOND, NOW(), ?)", Long.class, until);
            if (remain <= 0) {
                jdbc.update("DELETE FROM sys_login_attempt WHERE USERNAME = ?", username);
                return 0;
            }
            return remain;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    public void onSuccess(String username, String userId, String jti, long expiresAt,
                          String ip, String userAgent) {
        JdbcTemplate jdbc = jdbc();
        if (jdbc == null) {
            return;
        }
        try {
            jdbc.update("DELETE FROM sys_login_attempt WHERE USERNAME = ?", username);
        } catch (RuntimeException ignored) {

        }
        writeLog(jdbc, username, userId, true, null, ip, userAgent);
        try {
            jdbc.update("INSERT INTO sys_online_session"
                            + " (ID, USER_ID, USERNAME, JTI, EXPIRES_AT, LOGIN_TIME, LAST_SEEN, IP, USER_AGENT, STATUS)"
                            + " VALUES (?, ?, ?, ?, ?, NOW(), NOW(), ?, ?, '1')",
                    UUID.randomUUID().toString(), userId, username,
                    jti, expiresAt, ip, truncate(userAgent, 500));
        } catch (RuntimeException ignored) {

        }
    }

    public void onFailure(String username, String userId, String reason,
                          boolean userExists, String ip, String userAgent) {
        JdbcTemplate jdbc = jdbc();
        if (jdbc == null) {
            return;
        }
        writeLog(jdbc, username, userId, false, reason, ip, userAgent);
        if (!userExists || username == null || username.isBlank()) {
            return;
        }
        try {
            jdbc.update("INSERT INTO sys_login_attempt"
                            + " (USERNAME, FAIL_COUNT, FIRST_FAIL_AT, LAST_FAIL_AT)"
                            + " VALUES (?, 1, NOW(), NOW())"
                            + " ON DUPLICATE KEY UPDATE"
                            + "   FAIL_COUNT = FAIL_COUNT + 1,"
                            + "   LAST_FAIL_AT = NOW(),"
                            + "   LOCK_UNTIL = IF(FAIL_COUNT >= ?, DATE_ADD(NOW(), INTERVAL ? MINUTE), LOCK_UNTIL)",
                    username, maxFailures, lockMinutes);
        } catch (RuntimeException ignored) {

        }
    }

    public void onRejected(String username, String reason, String ip, String userAgent) {
        JdbcTemplate jdbc = jdbc();
        if (jdbc == null) {
            return;
        }
        writeLog(jdbc, username, null, false, reason, ip, userAgent);
    }

    public void onLogout(String jti) {
        JdbcTemplate jdbc = jdbc();
        if (jdbc == null || jti == null || jti.isBlank()) {
            return;
        }
        try {
            jdbc.update("UPDATE sys_online_session SET STATUS = '0', LAST_SEEN = NOW()"
                    + " WHERE JTI = ? AND STATUS = '1'", jti);
        } catch (RuntimeException ignored) {

        }
    }

    public void touch(String jti) {
        JdbcTemplate jdbc = jdbc();
        if (jdbc == null || jti == null || jti.isBlank()) {
            return;
        }
        try {
            jdbc.update("UPDATE sys_online_session SET LAST_SEEN = NOW() WHERE JTI = ? AND STATUS = '1'", jti);
        } catch (RuntimeException ignored) {

        }
    }

    private void writeLog(JdbcTemplate jdbc, String username, String userId, boolean success,
                          String reason, String ip, String userAgent) {
        try {
            jdbc.update("INSERT INTO sys_login_log"
                            + " (ID, USERNAME, USER_ID, LOGIN_TIME, IP, USER_AGENT, SUCCESS, REASON)"
                            + " VALUES (?, ?, ?, NOW(), ?, ?, ?, ?)",
                    UUID.randomUUID().toString(), truncate(username, 100), userId,
                    truncate(ip, 64), truncate(userAgent, 500), success ? 1 : 0, truncate(reason, 200));
        } catch (RuntimeException ignored) {

        }
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
