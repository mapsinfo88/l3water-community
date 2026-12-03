package com.l3water.bpmadapter.auth;

import com.l3water.bpmadapter.config.BpmDbUrlPresentCondition;
import com.l3water.security.jwt.RevocationStore;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Conditional(BpmDbUrlPresentCondition.class)
public class DbRevocationStore implements RevocationStore {

    private final JdbcTemplate jdbc;

    public DbRevocationStore(JdbcTemplate equipJdbcTemplate) {
        this.jdbc = equipJdbcTemplate;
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
