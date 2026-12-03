package com.l3water.dispatch.query;

import java.util.Date;
import java.util.List;
import java.util.Map;

public interface DispatchQueryPort {

    int updateEventAddr(String eventId, double x, double y);

    int updateEventRegState(List<String> eventIds, int isReg, Date regTime, Map<String, Object> extra);

    int insertEvent(Map<String, Object> event);

    int insertEventReportRef(String userId, String eventId, Date reportTime);

    List<Map<String, Object>> selectEventList(String keyword, Integer isReg, String sourceId,
                                              int offset, int limit);

    long countEventList(String keyword, Integer isReg, String sourceId);

    int insertAttachment(Map<String, Object> attachment);

    List<Map<String, Object>> selectAttachmentsByBatch(String batchNum);

    int deleteAttachmentById(String id);

    int insertEventAudit(Map<String, Object> audit);

    List<Map<String, Object>> selectEventAudit(String eventId);

    List<Map<String, Object>> selectAlarmInfoByIds(List<String> ids);

    int updateAlarmStatus(List<String> ids, int status);

    List<Map<String, Object>> selectReportUsers();

    String selectUserNameById(String userId);

    Map<String, Object> selectRepairMonthReport(String startTime, String endTime, String userId);

    Map<String, Object> selectStopWaterMonthReport(String startTime, String endTime, String userId);
}
