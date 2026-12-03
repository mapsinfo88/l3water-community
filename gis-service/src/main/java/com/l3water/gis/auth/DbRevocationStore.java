package com.l3water.gis.auth;

import com.l3water.gis.config.GisAuthDbUrlPresentCondition;
import com.l3water.security.jwt.RevocationStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Conditional(GisAuthDbUrlPresentCondition.class)
public class DbRevocationStore implements RevocationStore {

    private final JdbcTemplate jdbc;

    public DbRevocationStore(@Qualifier("gisAuthJdbcTemplate") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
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
