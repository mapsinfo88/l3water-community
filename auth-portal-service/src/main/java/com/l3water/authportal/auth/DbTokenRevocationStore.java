package com.l3water.authportal.auth;

import com.l3water.authportal.config.AuthDbUrlPresentCondition;
import com.l3water.security.jwt.RevocationStore;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Conditional(AuthDbUrlPresentCondition.class)
public class DbTokenRevocationStore implements RevocationStore {

    private final JdbcTemplate jdbc;

    public DbTokenRevocationStore(JdbcTemplate authJdbcTemplate) {
        this.jdbc = authJdbcTemplate;
    }

    @Override
    public boolean isRevoked(String jti) {
        try {
            Integer n = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_token_revoke WHERE jti = ?", Integer.class, jti);
            return n != null && n > 0;
        } catch (RuntimeException e) {

            return true;
        }
    }

    public void revoke(String jti, long expiresAtEpochSecond) {

        long now = System.currentTimeMillis() / 1000L;
        jdbc.update("INSERT INTO sys_token_revoke (jti, revoked_at, expires_at) VALUES (?,?,?) "
                + "ON DUPLICATE KEY UPDATE revoked_at = revoked_at", jti, now, expiresAtEpochSecond);

        jdbc.update("DELETE FROM sys_token_revoke WHERE expires_at < ?", now);
    }
}
