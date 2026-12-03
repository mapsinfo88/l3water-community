package com.l3water.equip.query;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.sql.Timestamp;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import com.l3water.equip.bpm.BpmClient;

class EquipTaskCodeTest {

    @Test
    void 新增任务单写入17位单号() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        JdbcEquipQuery query = new JdbcEquipQuery(jdbc, new BpmClient());

        query.insertEquipTask("E1", "P1", 0, "未分配");

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(contains("Code"), eq("E1"), eq("P1"), code.capture(),
                eq(0), eq("未分配"), any(Timestamp.class));
        assertTrue(code.getValue().matches("\\d{17}"), "单号应为 yyyyMMddHHmmss+3位随机: " + code.getValue());
    }
}
