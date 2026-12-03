package com.l3water.mobile.auth;

import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.l3water.mobile.config.MobileDbUrlPresentCondition;
import com.l3water.security.jwt.RevocationStore;

@Component
@Conditional(MobileDbUrlPresentCondition.class)
public class DbRevocationStore implements RevocationStore {

    private final JdbcTemplate jdbc;

    public DbRevocationStore(JdbcTemplate mobileJdbcTemplate) {
        this.jdbc = mobileJdbcTemplate;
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
}
