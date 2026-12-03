package com.l3water.dispatch.auth;

import com.l3water.dispatch.config.DispatchDbUrlPresentCondition;
import com.l3water.security.jwt.RevocationStore;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Conditional(DispatchDbUrlPresentCondition.class)
public class DbRevocationStore implements RevocationStore {

    private final JdbcTemplate jdbc;

    public DbRevocationStore(JdbcTemplate dispatchJdbcTemplate) {
        this.jdbc = dispatchJdbcTemplate;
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
