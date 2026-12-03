package com.l3water.system.alarmsetting;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.l3water.system.config.SystemDbUrlPresentCondition;

@Component
@Conditional(SystemDbUrlPresentCondition.class)
public class JdbcAlarmSettingQuery implements AlarmSettingQueryPort {

    private static final String COLS =
            "Setting_ID as settingId, Alarm_Code as alarmCode, Alarm_Name as alarmName,"
                    + " Alarm_Item as alarmItem, Upper_Limit as upperLimit, Lower_Limit as lowerLimit";

    private static final org.springframework.jdbc.core.RowMapper<Map<String, Object>> MAPPER = (rs, n) -> {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("settingId", rs.getObject("settingId"));
        m.put("alarmCode", rs.getString("alarmCode"));
        m.put("alarmName", rs.getString("alarmName"));
        m.put("alarmItem", rs.getString("alarmItem"));
        m.put("upperLimit", rs.getBigDecimal("upperLimit"));
        m.put("lowerLimit", rs.getBigDecimal("lowerLimit"));
        return m;
    };

    private final JdbcTemplate jdbc;
    private volatile Set<String> colCache;

    @Autowired
    public JdbcAlarmSettingQuery(JdbcTemplate systemJdbcTemplate) {
        this.jdbc = systemJdbcTemplate;
    }

    @Override
    public Map<String, Object> selectById(Integer settingId) {
        List<Map<String, Object>> rows = jdbc.query(
                "select " + COLS + " from alarmsetting where Setting_ID = ?", MAPPER, settingId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public int insert(Map<String, Object> a) {
        return jdbc.update("insert into alarmsetting (Alarm_Code, Alarm_Name, Alarm_Item, Upper_Limit, Lower_Limit)"
                        + " values (?,?,?,?,?)",
                a.get("alarmCode"), a.get("alarmName"), a.get("alarmItem"),
                a.get("upperLimit"), a.get("lowerLimit"));
    }

    @Override
    public int updateSelective(Map<String, Object> a) {

        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        String[][] map = {{"alarmCode", "Alarm_Code"}, {"alarmName", "Alarm_Name"},
                {"alarmItem", "Alarm_Item"}, {"upperLimit", "Upper_Limit"}, {"lowerLimit", "Lower_Limit"}};
        for (String[] kv : map) {
            Object v = a.get(kv[0]);
            if (v != null) {
                sets.add(kv[1] + " = ?");
                args.add(v);
            }
        }
        if (sets.isEmpty()) {
            return 0;
        }
        args.add(a.get("settingId"));
        return jdbc.update("update alarmsetting set " + String.join(", ", sets) + " where Setting_ID = ?",
                args.toArray());
    }

    @Override
    public int deleteByIds(List<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        String marks = String.join(",", Collections.nCopies(ids.size(), "?"));
        return jdbc.update("delete from alarmsetting where Setting_ID in (" + marks + ")", ids.toArray());
    }

    @Override
    public Set<String> columns() {
        if (colCache == null) {
            Set<String> s = new LinkedHashSet<>();
            jdbc.queryForList("select column_name from information_schema.columns"
                            + " where table_schema = database() and table_name = 'alarmsetting'", String.class)
                    .forEach(c -> s.add(c.toLowerCase()));
            colCache = s;
        }
        return colCache;
    }

    @Override
    public List<Map<String, Object>> selectAll() {
        return jdbc.query("select " + COLS + " from alarmsetting order by Setting_ID", MAPPER);
    }

    @Override
    public void reset() {

    }
}
