package com.l3water.authportal.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class DbTokenRevocationStoreTest {

    private static final class RecordingJdbcTemplate extends JdbcTemplate {
        private final List<String> sqls = new ArrayList<>();
        private final List<Object[]> args = new ArrayList<>();

        @Override
        public int update(String sql, Object... values) {
            sqls.add(sql);
            args.add(values);
            return 1;
        }
    }

    @Test
    void revokeBindsEpochSecondsAsLongNotTimestamp() {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate();
        DbTokenRevocationStore store = new DbTokenRevocationStore(jdbc);

        String jti = "119d1f1aa81cb5a3556c4d2fb0c0";
        long expiresAt = 1793477266L;

        store.revoke(jti, expiresAt);

        assertThat(jdbc.sqls).hasSize(2);
        assertThat(jdbc.sqls.get(0)).startsWith("INSERT INTO sys_token_revoke");
        assertThat(jdbc.sqls.get(1)).startsWith("DELETE FROM sys_token_revoke");

        Object[] insert = jdbc.args.get(0);
        assertThat(insert).hasSize(3);
        assertThat(insert[0]).isEqualTo(jti);
        assertThat(insert[1])
                .as("BIGINT 列 revoked_at 必须绑 Long 秒，不能是 Timestamp")
                .isInstanceOf(Long.class);
        assertThat(insert[2])
                .as("BIGINT 列 expires_at 必须绑 Long 秒，不能是 Timestamp")
                .isInstanceOf(Long.class)
                .isEqualTo(expiresAt);

        long now = (Long) insert[1];
        assertThat(now).isBetween(1_700_000_000L, 2_100_000_000L);

        Object[] delete = jdbc.args.get(1);
        assertThat(delete).hasSize(1);
        assertThat(delete[0])
                .as("清理条件必须与写入同类型，否则会漏删过期行")
                .isInstanceOf(Long.class)
                .isEqualTo((Object) now);
    }
}
