package com.l3water.alarm.alarminfo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("test")
public class InMemoryAlarmInfoQuery {

    @Bean
    public AlarmInfoQueryPort inMemoryAlarmInfoQueryPort() {
        return new Impl();
    }

    static class Impl implements AlarmInfoQueryPort {

        private final List<Map<String, Object>> rows = new ArrayList<>();

        Impl() {
            rows.add(row(1, "ALM001", "压力超上限", "press", "2026-10-31", 120, 2));
            rows.add(row(2, "ALM002", "流量低于下限", "flow", "2026-10-31", 5, 1));
        }

        private Map<String, Object> row(int id, String code, String name, String item,
                                        String time, int value, int status) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("alarmCode", code);
            m.put("alarmName", name);
            m.put("alarmItem", item);
            m.put("alarmTime", time);
            m.put("alarmValue", value);
            m.put("alarmStatus", status);
            return m;
        }

        @Override
        public List<Map<String, Object>> selectByMaxTime() {
            List<Map<String, Object>> out = new ArrayList<>();
            rows.forEach(r -> out.add(new LinkedHashMap<>(r)));
            return out;
        }
    }
}
