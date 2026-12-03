package com.l3water.dispatch.query;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.l3water.dispatch.config.DispatchDbUrlPresentCondition;

@Component
@Conditional(DispatchDbUrlPresentCondition.class)
public class JdbcDispatchQuery implements DispatchQueryPort {

    private final JdbcTemplate jdbc;

    @Autowired(required = false)
    @Qualifier("alarmJdbcTemplate")
    private JdbcTemplate alarmJdbc;

    @Autowired
    public JdbcDispatchQuery(JdbcTemplate dispatchJdbcTemplate) {
        this.jdbc = dispatchJdbcTemplate;
    }

    private JdbcTemplate alarmTarget() {
        return alarmJdbc != null ? alarmJdbc : jdbc;
    }

    @Override
    public int updateEventAddr(String eventId, double x, double y) {
        return jdbc.update("update event set Event_Addr_X = ?, Event_Addr_Y = ? where Event_ID = ?",
                x, y, eventId);
    }

    private static final Map<String, String> EVENT_EXTRA_COLUMNS = Map.of(
            "eventLevel", "Event_Level",
            "eventReason", "Event_Reason",
            "limitTime", "Limit_Time",
            "sendType", "Send_type",
            "eventDes", "Event_Des",
            "eventAddr", "Event_Addr");

    @Override
    public int updateEventRegState(List<String> eventIds, int isReg, Date regTime, Map<String, Object> extra) {
        if (eventIds == null || eventIds.isEmpty()) {
            return 0;
        }
        StringBuilder sql = new StringBuilder("update event set Is_Reg = ?, Reg_Time = ?");
        List<Object> args = new ArrayList<>();
        args.add(isReg);
        args.add(regTime);
        if (extra != null) {
            for (Map.Entry<String, String> e : EVENT_EXTRA_COLUMNS.entrySet()) {
                Object v = extra.get(e.getKey());
                if (v != null) {
                    sql.append(", ").append(e.getValue()).append(" = ?");
                    args.add(v);
                }
            }
        }
        String in = String.join(",", Collections.nCopies(eventIds.size(), "?"));
        args.addAll(eventIds);
        sql.append(" where Event_ID in (").append(in).append(')');
        return jdbc.update(sql.toString(), args.toArray());
    }

    @Override
    public int insertEvent(Map<String, Object> e) {
        return jdbc.update("insert into event (Event_ID, Source_ID, DeviceType_ID, EventType_ID, "
                        + "PatroResult_ID, Create_Time, Event_Des, Event_Addr, User_Telphone, Video, Image, "
                        + "Event_Level, Reg_Time, Is_Reg, Send_time, Limit_Time, Event_Reason, End_Time, "
                        + "Process_ID, Event_Addr_X, Event_Addr_Y, Batch_Num, Send_Type, Finish_Time) "
                        + "values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                e.get("eventId"), e.get("sourceId"), e.get("devicetypeId"), e.get("eventtypeId"),
                e.get("patroresultId"), e.get("createTime"), e.get("eventDes"), e.get("eventAddr"),
                e.get("userTelphone"), e.get("video"), e.get("image"), e.get("eventLevel"),
                e.get("regTime"), e.get("isReg"), e.get("sendTime"), e.get("limitTime"),
                e.get("eventReason"), e.get("endTime"), e.get("processId"),
                e.get("eventAddrX"), e.get("eventAddrY"), e.get("batchNum"), e.get("sendType"),
                e.get("finishTime"));
    }

    @Override
    public int insertEventReportRef(String userId, String eventId, Date reportTime) {
        return jdbc.update("insert into event_report_ref (User_ID, Event_ID, Report_Time) values (?,?,?)",
                userId, eventId, reportTime);
    }

    @Override
    public List<Map<String, Object>> selectEventList(String keyword, Integer isReg, String sourceId,
                                                     int offset, int limit) {
        StringBuilder sql = new StringBuilder(
                "select Event_ID eventId, Source_ID sourceId, Event_Des eventDes, Event_Addr eventAddr,"
                        + " Event_Level eventLevel, Reg_Time regTime, Is_Reg isReg,"
                        + " Event_Addr_X eventAddrX, Event_Addr_Y eventAddrY, Batch_Num batchNum,"
                        + " Create_Time createTime, User_Telphone userTelphone, Video video, Image image,"
                        + " Event_Reason eventReason, Limit_Time limitTime, Send_time sendTime,"

                        + " (select u.REALNAME from event_report_ref r"
                        + "    join sys_user u on u.ID = r.User_ID"
                        + "    where r.Event_ID = event.Event_ID and r.User_ID is not null"
                        + "    limit 1) reporter"
                        + " from event where 1=1");
        List<Object> args = new ArrayList<>();
        appendEventFilter(sql, args, keyword, isReg, sourceId);
        sql.append(eventListOrderBy(isReg));
        args.add(limit);
        args.add(offset);
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    static String eventListOrderBy(Integer isReg) {
        String primary;
        if (isReg != null && (isReg == 0 || isReg == -1)) {
            primary = "Create_Time";
        } else if (isReg != null && isReg == 2) {
            primary = "Send_time";
        } else {
            primary = "Reg_Time";
        }
        return " order by " + primary + " desc, Event_ID desc limit ? offset ?";
    }

    @Override
    public long countEventList(String keyword, Integer isReg, String sourceId) {
        StringBuilder sql = new StringBuilder("select count(1) from event where 1=1");
        List<Object> args = new ArrayList<>();
        appendEventFilter(sql, args, keyword, isReg, sourceId);
        Long n = jdbc.queryForObject(sql.toString(), Long.class, args.toArray());
        return n == null ? 0L : n;
    }

    private void appendEventFilter(StringBuilder sql, List<Object> args, String keyword,
                                   Integer isReg, String sourceId) {
        if (isReg == null) {
            sql.append(" and Is_Reg in (1,2)");
        } else {
            sql.append(" and Is_Reg = ?");
            args.add(isReg);
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" and (Event_ID like ? or Event_Des like ?)");
            args.add("%" + keyword + "%");
            args.add("%" + keyword + "%");
        }
        if (sourceId != null && !sourceId.isBlank()) {
            sql.append(" and Source_ID = ?");
            args.add(sourceId.trim());
        }
    }

    @Override
    public int insertAttachment(Map<String, Object> a) {
        return jdbc.update("insert into attachment (Id, Batch_Num, File_Name, File_Suffixes, Path, "
                        + "From_User, Create_Time) values (?,?,?,?,?,?,?)",
                a.get("id"), a.get("batchNum"), a.get("fileName"), a.get("fileSuffixes"),
                a.get("path"), a.get("fromUser"), a.get("createTime"));
    }

    @Override
    public List<Map<String, Object>> selectAttachmentsByBatch(String batchNum) {
        return jdbc.queryForList("select Id, Batch_Num, File_Name, File_Suffixes, Path, From_User, "
                + "Create_Time from attachment where Batch_Num = ?", batchNum);
    }

    @Override
    public int deleteAttachmentById(String id) {
        return jdbc.update("delete from attachment where Id = ?", id);
    }

    @Override
    public int insertEventAudit(Map<String, Object> a) {
        return jdbc.update("insert into event_audit (event_id, action, from_state, to_state, "
                        + "operator_id, operator_name, reason, oper_time) values (?,?,?,?,?,?,?,?)",
                a.get("eventId"), a.get("action"), a.get("fromState"), a.get("toState"),
                a.get("operatorId"), a.get("operatorName"), a.get("reason"), a.get("operTime"));
    }

    @Override
    public List<Map<String, Object>> selectEventAudit(String eventId) {
        return jdbc.queryForList("select id, event_id, action, from_state, to_state, operator_id, "
                + "operator_name, reason, oper_time from event_audit where event_id = ? order by oper_time asc",
                eventId);
    }

    @Override
    public List<Map<String, Object>> selectAlarmInfoByIds(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        JdbcTemplate t = alarmTarget();
        String in = String.join(",", Collections.nCopies(ids.size(), "?"));
        return t.queryForList("select ID, Alarm_Code, Alarm_Name, Alarm_Item, Alarm_Time, "
                + "Alarm_Value, Alarm_Status from productdata.alarminfo where ID in (" + in + ")",
                ids.toArray());
    }

    @Override
    public int updateAlarmStatus(List<String> ids, int status) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        JdbcTemplate t = alarmTarget();
        String in = String.join(",", Collections.nCopies(ids.size(), "?"));
        List<Object> args = new ArrayList<>();
        args.add(status);
        args.addAll(ids);
        return t.update("update productdata.alarminfo set Alarm_Status = ? where ID in (" + in + ")",
                args.toArray());
    }

    @Override
    public List<Map<String, Object>> selectReportUsers() {

        return jdbc.queryForList("select ID, REALNAME, USERNAME from SYS_USER");
    }

    @Override
    public String selectUserNameById(String userId) {
        List<String> rows = jdbc.queryForList("select REALNAME from SYS_USER where ID = ?", String.class, userId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public Map<String, Object> selectRepairMonthReport(String startTime, String endTime, String userId) {

        MonthWhere where = repairWhere(startTime, endTime, userId);
        String sql = REPAIR_SQL.replace("/*WHERE*/", where.sql());
        List<Map<String, Object>> rows = jdbc.queryForList(sql, where.args().toArray());
        return rows.isEmpty() ? null : new LinkedHashMap<>(rows.get(0));
    }

    @Override
    public Map<String, Object> selectStopWaterMonthReport(String startTime, String endTime, String userId) {

        MonthWhere where = stopWaterWhere(startTime, endTime, userId);
        String sql = STOP_WATER_SQL.replace("/*WHERE*/", where.sql());
        List<Map<String, Object>> rows = jdbc.queryForList(sql, where.args().toArray());
        return rows.isEmpty() ? null : new LinkedHashMap<>(rows.get(0));
    }

    private record MonthWhere(String sql, List<Object> args) {
    }

    private static List<Object> monthArgs(String startTime, String endTime, String userId) {
        List<Object> args = new ArrayList<>(3);
        if (startTime != null && !startTime.isBlank()) {
            args.add(startTime);
        }
        if (endTime != null && !endTime.isBlank()) {
            args.add(endTime);
        }
        if (userId != null && !userId.isBlank()) {
            args.add(userId);
        }
        return args;
    }

    private static MonthWhere repairWhere(String startTime, String endTime, String userId) {
        StringBuilder sb = new StringBuilder(" where 1=1");
        if (startTime != null && !startTime.isBlank()) {
            sb.append(" and Send_Time > ?");
        }
        if (endTime != null && !endTime.isBlank()) {
            sb.append(" and Send_Time < ?");
        }
        if (userId != null && !userId.isBlank()) {
            sb.append(" and Operator = ?");
        }
        sb.append(" and Task_State > 0");
        return new MonthWhere(sb.toString(), monthArgs(startTime, endTime, userId));
    }

    private static MonthWhere stopWaterWhere(String startTime, String endTime, String userId) {
        StringBuilder sb = new StringBuilder(" where 1=1");
        if (startTime != null && !startTime.isBlank()) {
            sb.append(" and Lock_Valve_Time > ?");
        }
        if (endTime != null && !endTime.isBlank()) {
            sb.append(" and Open_Valve_Time < ?");
        }
        if (userId != null && !userId.isBlank()) {
            sb.append(" and Operator = ?");
        }
        sb.append(" and Task_State > 0");
        return new MonthWhere(sb.toString(), monthArgs(startTime, endTime, userId));
    }

    private static final String REPAIR_SQL = """
            with water as (select * from work_repair /*WHERE*/),
                 reason as (select c.Repair_ID, c.RunWater_Reason_Type
                            from water w left join runwaterreason c on c.Repair_ID = w.Repair_ID)
            select
            (select count(1) from water) as totalCount1,
            (select count(1) from water where find_in_set('1', Pipe_Diameter)) as countByDiameter1,
            (select count(1) from water where find_in_set('2', Pipe_Diameter)) as countByDiameter2,
            (select count(1) from water where find_in_set('1', Pipe_Mateial)) as countByMateial,
            (select count(1) from water where find_in_set('2', Pipe_Mateial)) as countByMateia2,
            (select count(1) from water where find_in_set('3', Pipe_Mateial)) as countByMateia3,
            (select count(1) from water where find_in_set('4', Pipe_Mateial)) as countByMateia4,
            (select count(1) from water where find_in_set('5', Pipe_Mateial)) as countByMateia5,
            (select count(1) from water where find_in_set('6', Pipe_Mateial)) as countByMateia6,
            (select count(1) from water where find_in_set('1', Pipe_Mateial)) as countByMaterial,
            (select count(1) from water where find_in_set('2', Pipe_Mateial)) as countByMaterial2,
            (select count(1) from water where find_in_set('3', Pipe_Mateial)) as countByMaterial3,
            (select count(1) from water where find_in_set('4', Pipe_Mateial)) as countByMaterial4,
            (select count(1) from water where find_in_set('5', Pipe_Mateial)) as countByMaterial5,
            (select count(1) from water where find_in_set('6', Pipe_Mateial)) as countByMaterial6,
            (select count(1) from reason where RunWater_Reason_Type = '1') as countByReason1,
            (select count(1) from reason where RunWater_Reason_Type = '2') as countByReason2,
            (select count(1) from reason where RunWater_Reason_Type = '3') as countByReason3,
            (select count(1) from reason where RunWater_Reason_Type = '4') as countByReason4,
            (select count(1) from reason where RunWater_Reason_Type = '5') as countByReason5,
            (select count(1) from reason where RunWater_Reason_Type = '6') as countByReason6,
            (select count(1) from reason where RunWater_Reason_Type = '7') as countByReason7,
            (select count(1) from reason where RunWater_Reason_Type = '8') as countByReason8,
            (select count(1) from reason where RunWater_Reason_Type = '9') as countByReason9
            """;

    private static final String STOP_WATER_SQL = """
            with water as (select *, timestampdiff(hour, Open_Valve_Time, Lock_Valve_Time) as lastHour
                           from work_watersupply /*WHERE*/),
                 reason as (select c.CutWater_ID, c.CutWater_Reason_Type
                            from water w left join cutwaterreason c on c.CutWater_ID = w.CutWater_ID)
            select
            (select count(1) from water) as totalCount1,
            (select count(1) from water where hour(Lock_Valve_Time) between 6 and 18) as totalCount2,
            (select count(1) from water where hour(Lock_Valve_Time) < 6 or hour(Lock_Valve_Time) > 18) as totalCount3,
            (select count(1) from water where lastHour >= 4) as totalCount4,
            (select count(1) from water where CutWater_Area_Total = 1) as countByArea1,
            (select count(1) from water where CutWater_Area_Total = 2) as countByArea2,
            (select count(1) from water where CutWater_Area_Total = 3) as countByArea3,
            (select count(1) from water where CutWater_Area_Total = 4) as countByArea4,
            (select count(1) from water where CutWater_Area_Total = 5) as countByArea5,
            (select count(1) from water where CutWater_Area_Total = 6) as countByArea6,
            (select count(1) from water where CutWater_Area_Total = 7) as countByArea7,
            (select count(1) from water where CutWater_Area_Total = 8) as countByArea8,
            (select count(1) from water where lastHour >= 0 and lastHour < 4) as countByLastHour1,
            (select count(1) from water where lastHour >= 4 and lastHour < 8) as countByLastHour2,
            (select count(1) from water where lastHour >= 8 and lastHour < 24) as countByLastHour3,
            (select count(1) from water where lastHour >= 24) as countByLastHour4,
            (select count(1) from reason where CutWater_Reason_Type = '1') as countByReason1,
            (select count(1) from reason where CutWater_Reason_Type = '2') as countByReason2,
            (select count(1) from reason where CutWater_Reason_Type = '3') as countByReason3,
            (select count(1) from reason where CutWater_Reason_Type = '4') as countByReason4,
            (select count(1) from reason where CutWater_Reason_Type = '5') as countByReason5,
            (select count(1) from reason where CutWater_Reason_Type = '6') as countByReason6
            """;
}
