package com.l3water.alarm.alarminfo;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.l3water.alarm.config.AlarmDbUrlPresentCondition;

@Component
@Conditional(AlarmDbUrlPresentCondition.class)
public class JdbcAlarmInfoQuery implements AlarmInfoQueryPort {

    private static final String SQL = "select ID as id, Alarm_Code as alarmCode, Alarm_Name as alarmName,"
            + " Alarm_Item as alarmItem, Alarm_Time as alarmTime, Alarm_Value as alarmValue,"
            + " Alarm_Status as alarmStatus"
            + " from alarminfo where Alarm_Time = (select max(Alarm_Time) from alarminfo) order by ID";

    private static final org.springframework.jdbc.core.RowMapper<Map<String, Object>> MAPPER = (rs, n) -> {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getObject("id"));
        m.put("alarmCode", rs.getString("alarmCode"));
        m.put("alarmName", rs.getString("alarmName"));
        m.put("alarmItem", rs.getString("alarmItem"));
        m.put("alarmTime", rs.getObject("alarmTime"));
        m.put("alarmValue", rs.getBigDecimal("alarmValue"));
        m.put("alarmStatus", rs.getObject("alarmStatus"));
        return m;
    };

    private final JdbcTemplate jdbc;

    @Autowired
    public JdbcAlarmInfoQuery(JdbcTemplate alarmJdbcTemplate) {
        this.jdbc = alarmJdbcTemplate;
    }

    @Override
    public List<Map<String, Object>> selectByMaxTime() {
        return jdbc.query(SQL, MAPPER);
    }
}
