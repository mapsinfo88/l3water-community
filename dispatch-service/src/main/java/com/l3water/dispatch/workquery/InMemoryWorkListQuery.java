package com.l3water.dispatch.workquery;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import com.l3water.dispatch.work.WorkDomain;

@Configuration
@Profile("test")
public class InMemoryWorkListQuery {

    @Bean
    public WorkQueryPort inMemoryWorkListQueryPort() {
        return new Impl();
    }

    static class Impl implements WorkQueryPort {

        private final Map<String, List<Map<String, Object>>> tables = new LinkedHashMap<>();

        Impl() {
            List<Map<String, Object>> leak = new ArrayList<>();
            leak.add(row("Leak_ID", "L3WQ-A", "Code", "L3WQ-A-CODE", "OperatorName", "张三",
                    "Leak_Limit_Time", "3", "Task_State", "1", "Send_Time", "2026-10-20 09:00:00",
                    "Leak_addr", "学院路 1 号", "Event_ID", "E-A"));
            leak.add(row("Leak_ID", "L3WQ-B", "Code", "L3WQ-B-CODE", "OperatorName", "李四",
                    "Leak_Limit_Time", "5", "Task_State", "5", "Send_Time", "2026-10-25 10:00:00",
                    "Leak_addr", "学院路 2 号", "Event_ID", "E-B"));
            leak.add(row("Leak_ID", "L3WQ-C", "Code", "L3WQ-C-CODE", "OperatorName", "王五",
                    "Leak_Limit_Time", "2", "Task_State", "2", "Send_Time", "2026-10-30 11:00:00",
                    "Leak_addr", "幸福街 3 号", "Event_ID", "E-C"));
            tables.put("work_leak", leak);

            List<Map<String, Object>> loc = new ArrayList<>();
            loc.add(row("Location_ID", "L3WQ-L1", "Code", "L3WQ-L1-CODE", "OperatorName", "赵六",
                    "Limit_Hour", "12", "Task_State", "1", "Send_Time", "2026-10-21 08:00:00",
                    "Location_Addr", "建设路 9 号", "Event_ID", "E-L"));
            tables.put("work_location", loc);
        }

        private static Map<String, Object> row(String... kv) {
            Map<String, Object> m = new LinkedHashMap<>();
            for (int i = 0; i < kv.length; i += 2) {
                m.put(kv[i], kv[i + 1]);
            }
            return m;
        }

        private List<Map<String, Object>> table(WorkDomain d) {
            return tables.getOrDefault(d.table, new ArrayList<>());
        }

        @Override
        public Page list(WorkDomain d, Filters f, int pageNo, int pageSize) {
            List<Map<String, Object>> rows = new ArrayList<>();
            for (Map<String, Object> r : table(d)) {
                if (f != null) {
                    if (f.taskStatuses() != null && !f.taskStatuses().isEmpty()
                            && !f.taskStatuses().contains(String.valueOf(r.get("Task_State")))) {
                        continue;
                    }
                    if (f.keyword() != null && !f.keyword().isBlank()) {
                        String k = f.keyword().trim();
                        boolean hit = String.valueOf(r.get(d.pk)).contains(k)
                                || String.valueOf(r.getOrDefault("Leak_addr", r.get("Location_Addr"))).contains(k)
                                || String.valueOf(r.getOrDefault("Code", "")).contains(k);
                        if (!hit) {
                            continue;
                        }
                    }

                    if (f.operators() != null && !f.operators().isEmpty()
                            && !f.operators().contains(String.valueOf(r.get("Operator")))) {
                        continue;
                    }

                    if (f.startTime() != null) {
                        JdbcWorkListQuery.parseTime(f.startTime());
                    }
                    if (f.endTime() != null) {
                        JdbcWorkListQuery.parseTime(f.endTime());
                    }
                }
                rows.add(new LinkedHashMap<>(r));
            }
            rows.sort((a, b) -> {
                int c = String.valueOf(b.get("Send_Time")).compareTo(String.valueOf(a.get("Send_Time")));
                if (c != 0) {
                    return c;
                }
                return String.valueOf(b.get(d.pk)).compareTo(String.valueOf(a.get(d.pk)));
            });
            long total = rows.size();
            int from = Math.min((pageNo - 1) * pageSize, rows.size());
            int to = Math.min(from + pageSize, rows.size());
            int pages = (int) ((total + pageSize - 1) / pageSize);
            return new Page(rows.subList(from, to), pageNo, pageSize, total, pages);
        }

        @Override
        public Map<String, Object> detail(WorkDomain d, String id) {
            for (Map<String, Object> r : table(d)) {
                if (id != null && id.equals(String.valueOf(r.get(d.pk)))) {
                    return new LinkedHashMap<>(r);
                }
            }
            return null;
        }
    }
}
