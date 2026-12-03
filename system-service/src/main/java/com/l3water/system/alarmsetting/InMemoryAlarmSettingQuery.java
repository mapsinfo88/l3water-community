package com.l3water.system.alarmsetting;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("test")
public class InMemoryAlarmSettingQuery {

    @Bean
    public AlarmSettingQueryPort inMemoryAlarmSettingQueryPort() {
        return new Impl();
    }

    static class Impl implements AlarmSettingQueryPort {

        private final Map<Integer, Map<String, Object>> rows = new LinkedHashMap<>();
        private final AtomicInteger seq = new AtomicInteger(0);

        @Override
        public synchronized Map<String, Object> selectById(Integer settingId) {
            Map<String, Object> r = rows.get(settingId);
            return r == null ? null : new LinkedHashMap<>(r);
        }

        @Override
        public synchronized int insert(Map<String, Object> a) {
            int id = seq.incrementAndGet();
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("settingId", id);
            r.put("alarmCode", a.get("alarmCode"));
            r.put("alarmName", a.get("alarmName"));
            r.put("alarmItem", a.get("alarmItem"));
            r.put("upperLimit", a.get("upperLimit"));
            r.put("lowerLimit", a.get("lowerLimit"));
            rows.put(id, r);
            return 1;
        }

        @Override
        public synchronized int updateSelective(Map<String, Object> a) {
            Object raw = a.get("settingId");
            if (raw == null) {
                return 0;
            }
            Map<String, Object> r = rows.get(Integer.valueOf(String.valueOf(raw)));
            if (r == null) {
                return 0;
            }
            int n = 0;
            for (String k : new String[]{"alarmCode", "alarmName", "alarmItem", "upperLimit", "lowerLimit"}) {
                if (a.get(k) != null) {
                    r.put(k, a.get(k));
                    n++;
                }
            }
            return n;
        }

        @Override
        public synchronized int deleteByIds(List<Integer> ids) {
            int n = 0;
            for (Integer id : ids) {
                if (rows.remove(id) != null) {
                    n++;
                }
            }
            return n;
        }

        @Override
        public Set<String> columns() {
            Set<String> s = new LinkedHashSet<>();
            s.add("setting_id");
            s.add("alarm_code");
            s.add("alarm_name");
            s.add("alarm_item");
            s.add("upper_limit");
            s.add("lower_limit");
            return s;
        }

        @Override
        public synchronized List<Map<String, Object>> selectAll() {
            List<Map<String, Object>> out = new ArrayList<>();
            rows.values().forEach(r -> out.add(new LinkedHashMap<>(r)));
            return out;
        }

        @Override
        public synchronized void reset() {
            rows.clear();
            seq.set(0);
        }
    }
}
