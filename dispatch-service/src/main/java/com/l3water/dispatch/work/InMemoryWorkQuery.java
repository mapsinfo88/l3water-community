package com.l3water.dispatch.work;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("test")
public class InMemoryWorkQuery {

    @Bean
    public WorkQueryPort inMemoryWorkQueryPort() {
        return new Impl();
    }

    static class Impl implements WorkQueryPort {

        private final Map<String, Map<String, Map<String, Object>>> rows = new ConcurrentHashMap<>();
        private final AtomicInteger seq = new AtomicInteger();
        final List<Map<String, Object>> events = new ArrayList<>();
        final List<Map<String, Object>> attachments = new ArrayList<>();

        private static final Map<WorkDomain, Set<String>> COLS = new LinkedHashMap<>();

        static {
            for (WorkDomain d : WorkDomain.values()) {
                Set<String> s = new LinkedHashSet<>();
                s.add(d.pk.toLowerCase());
                s.add("event_id");
                s.add("task_state");
                s.add("process_id");
                s.add("send_time");
                s.add("sender");
                s.add("operator");
                s.add("finish_time");
                s.add("batch_num");
                s.add("code");
                s.add("event_level");
                s.add("eventdesc");
                s.add("leak_process");
                s.add("repair_id");
                s.add("repairform_id");
                s.add("cutwater_id");
                s.add("is_leak");
                COLS.put(d, s);
            }
        }

        @Override
        public Map<String, Object> selectRow(WorkDomain d, String id) {
            Map<String, Map<String, Object>> t = rows.get(d.table);
            if (t == null || id == null) {
                return null;
            }
            Map<String, Object> r = t.get(id);
            return r == null ? null : new LinkedHashMap<>(r);
        }

        @Override
        public int updateRow(WorkDomain d, String id, Map<String, Object> cols) {
            Map<String, Map<String, Object>> t = rows.get(d.table);
            if (t == null || !t.containsKey(id)) {
                return 0;
            }
            Set<String> allowed = columns(d);
            Map<String, Object> r = t.get(id);
            for (Map.Entry<String, Object> e : cols.entrySet()) {
                String k = e.getKey().toLowerCase();
                if (allowed.contains(k) && !k.equals(d.pk.toLowerCase())) {
                    r.put(k, e.getValue());
                }
            }
            return 1;
        }

        @Override
        public int replaceCutWaterReasons(String cutWaterId, List<String> reasonTypes) {
            return reasonTypes == null ? 0 : reasonTypes.size();
        }

        @Override
        public int insertRow(WorkDomain d, Map<String, Object> cols) {

            Object rawId = cols.containsKey(d.pk) ? cols.get(d.pk) : cols.get(d.pk.toLowerCase());
            if (rawId == null) {
                return 0;
            }
            String id = String.valueOf(rawId);
            Map<String, Object> r = new LinkedHashMap<>();
            cols.forEach((k, v) -> r.put(k.toLowerCase(), v));
            rows.computeIfAbsent(d.table, x -> new ConcurrentHashMap<>()).put(id, r);
            return 1;
        }

        @Override
        public Set<String> columns(WorkDomain d) {
            return COLS.get(d);
        }

        @Override
        public int updateEventAfterSend(String eventId, String sendType, Date sendTime) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("eventId", eventId);
            e.put("sendTime", sendTime);
            e.put("sendType", sendType);
            e.put("isReg", 2);
            events.add(e);
            return 1;
        }

        @Override
        public int updateEventFinishTime(String eventId, Date finishTime) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("eventId", eventId);
            e.put("finishTime", finishTime);
            events.add(e);
            return 1;
        }

        @Override
        public int linkParent(WorkDomain parentDomain, String parentId, String childColumn, String childId) {
            Map<String, Object> patch = new LinkedHashMap<>();
            patch.put(childColumn.toLowerCase(), childId);
            return updateRow(parentDomain, parentId, patch);
        }

        @Override
        public String nextBatchNum() {
            return "2026103100000" + String.format("%02d", seq.incrementAndGet());
        }

        @Override
        public int insertAttachment(Map<String, Object> a) {
            attachments.add(new LinkedHashMap<>(a));
            return 1;
        }

        @Override
        public List<String> attachmentsOf(String batchNum) {
            List<String> out = new ArrayList<>();
            for (Map<String, Object> a : attachments) {
                if (batchNum != null && batchNum.equals(a.get("batchNum"))) {
                    out.add(String.valueOf(a.get("fileName")));
                }
            }
            return out;
        }
    }
}
