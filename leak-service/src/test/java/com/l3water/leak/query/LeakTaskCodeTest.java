package com.l3water.leak.query;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.sql.Timestamp;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import com.l3water.leak.bpm.BpmClient;

class LeakTaskCodeTest {

    @Test
    void 新增任务单写入17位单号() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        JdbcLeakQuery query = new JdbcLeakQuery(jdbc, new BpmClient());

        query.insertLeakTask("T1", "P1", 0, "未分配");

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(contains("Code"), eq("T1"), eq("P1"), code.capture(),
                eq(0), eq("未分配"), any(Timestamp.class));
        assertTrue(code.getValue().matches("\\d{17}"), "单号应为 yyyyMMddHHmmss+3位随机: " + code.getValue());
    }
}
