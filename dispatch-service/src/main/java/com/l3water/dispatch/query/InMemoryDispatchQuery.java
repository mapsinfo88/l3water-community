package com.l3water.dispatch.query;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("test")
public class InMemoryDispatchQuery {

    @Bean
    public DispatchQueryPort inMemoryDispatchQueryPort() {
        return new DispatchQueryPort() {

            @Override
            public int updateEventAddr(String eventId, double x, double y) {
                return "NO_SUCH".equals(eventId) ? 0 : 1;
            }

            @Override
            public int updateEventRegState(List<String> eventIds, int isReg, Date regTime,
                                           Map<String, Object> extra) {
                return eventIds == null || eventIds.isEmpty() ? 0 : eventIds.size();
            }

            @Override
            public int insertEvent(Map<String, Object> event) {
                return 1;
            }

            @Override
            public int insertEventReportRef(String userId, String eventId, Date reportTime) {
                return 1;
            }

            @Override
            public int insertAttachment(Map<String, Object> attachment) {
                return 1;
            }

            @Override
            public List<Map<String, Object>> selectAttachmentsByBatch(String batchNum) {
                return List.of();
            }

            @Override
            public int deleteAttachmentById(String id) {
                return "NO_SUCH".equals(id) ? 0 : 1;
            }

            @Override
            public int insertEventAudit(Map<String, Object> audit) {
                return 0;
            }

            @Override
            public List<Map<String, Object>> selectEventAudit(String eventId) {
                return List.of();
            }

            @Override
            public List<Map<String, Object>> selectEventList(String keyword, Integer isReg, String sourceId,
                                                             int offset, int limit) {
                return List.of(row("eventId", "E0001", "sourceId", "4", "eventDes", "五里坨管网压力异常",
                        "eventAddr", "五里坨路", "eventLevel", 2, "regTime", "2026-11-01 09:00:00", "isReg", 1));
            }

            @Override
            public long countEventList(String keyword, Integer isReg, String sourceId) {
                return 1L;
            }

            @Override
            public List<Map<String, Object>> selectAlarmInfoByIds(List<String> ids) {
                if (ids == null || ids.isEmpty()) {
                    return List.of();
                }
                return List.of(row("ID", 1L, "Alarm_Name", "五里坨进水压力", "Alarm_Item", "超上限",
                        "Alarm_Value", 966, "Alarm_Status", 0));
            }

            @Override
            public int updateAlarmStatus(List<String> ids, int status) {
                return ids == null ? 0 : ids.size();
            }

            @Override
            public List<Map<String, Object>> selectReportUsers() {
                return List.of(row("ID", "u1", "REALNAME", "张三"));
            }

            @Override
            public String selectUserNameById(String userId) {
                return "张三";
            }

            @Override
            public Map<String, Object> selectRepairMonthReport(String startTime, String endTime, String userId) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("totalCount1", 106);
                m.put("countByDiameter1", 40);
                m.put("countByMateial", 12);
                m.put("countByReason1", 1);
                return m;
            }

            @Override
            public Map<String, Object> selectStopWaterMonthReport(String startTime, String endTime, String userId) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("totalCount1", 70);
                m.put("totalCount2", 55);
                m.put("countByArea1", 9);
                m.put("countByReason1", 3);
                return m;
            }
        };
    }

    private static Map<String, Object> row(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }
}
