package com.l3water.mobile.task;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcTaskQuery implements TaskQueryPort {

    private static final String UNION_SOURCE = """
            SELECT '0' AS taskType, '测漏工单' AS taskTypeName, CAST(l.Leak_ID AS CHAR) AS taskId,
                   l.Code AS code, l.Leak_addr AS addr, l.Leak_addr_X AS lon, l.Leak_addr_Y AS lat,
                   l.Event_Level AS eventLevel, l.Task_State AS taskState,
                   l.Send_Time AS sendTime, l.Sender AS sender, l.`Operator` AS operator,
                   l.Finish_Time AS finishTime,
                   -- 手册 5.2.4.1「时限」是整数小时数（Leak_Limit_Time 是 int，实测值 1/4），
                   -- 不是截止时刻。放进 limitTime 会被 DATE_FORMAT 当成日期抹成 NULL，
                   -- 故单独投影 limitHours，列表的"要求完成"对测漏工单留空由详情页展示。
                   NULL AS limitTime,
                   l.EventDesc AS description, l.Event_ID AS eventId, l.Batch_Num AS batchNum,
                   l.Update_Time AS updateTime, NULL AS planId,
                   NULL AS isCutWater, l.Expect_End_Time AS expectEndTime,
                   NULL AS planBeginTime, NULL AS planEndTime,
                   -- 养护类（手册 5.2.3）详情要用的四列。只有对应类型有真实值，
                   -- 其余分支补 NULL 占位；派生表列名取第一个分支的别名，故别名只在这里写一次。
                   NULL AS stopReason, NULL AS valveInfo,
                   NULL AS planCutWaterTime, NULL AS maintainMonth,
                   -- 测漏任务（手册 5.2.4）详情要用的两列：
                   -- limitHours=测漏工单时限（小时），planTarget=测漏任务单的「测漏对象」。
                   l.Leak_Limit_Time AS limitHours, NULL AS planTarget,
                   -- 任务开始时间只有巡检工单（routingtask.task_start_time）有业务含义，
                   -- 工单线未接单前没有"开始"这个动作，其余分支补 NULL 占位
                   NULL AS taskStartTime
              FROM work_leak l
             WHERE l.Code IS NOT NULL
            UNION ALL
            SELECT '1', '抢修', CAST(r.Repair_ID AS CHAR),
                   r.Code, r.Addr, r.Addr_X, r.Addr_Y,
                   r.Event_Level, r.Task_State,
                   r.Send_Time, r.Sender, r.`Operator`,
                   r.Finish_Time, r.Repair_LimitTime,
                   r.Acc_Desc, r.Event_ID, r.Batch_Num, r.Update_Time, NULL,
                   r.Is_CutWater, r.Expect_End_Time,
                   NULL, NULL,
                   NULL, NULL, NULL, NULL, NULL, NULL, NULL
              FROM work_repair r
             WHERE r.Code IS NOT NULL
            UNION ALL
            SELECT '2', '停水', CAST(w.CutWater_ID AS CHAR),
                   w.Code, w.Addr, w.Addr_X, w.Addr_Y,
                   w.Event_Level, w.Task_State,
                   w.Send_Time, w.Sender, w.`Operator`,
                   w.Finish_Time, w.Plan_End_Time,
                   w.CutWater_Reason, w.Event_ID, w.Batch_Num, w.Update_Time, NULL,
                   NULL, w.Plan_End_Time,
                   NULL, NULL,
                   -- 手册 5.2.3.2 只读区：停水原因 / 阀门信息 / 计划停水时间
                   -- 列名是老库既成拼写 Plan_CutWate_rTime（少一个 r 且带下划线），不能改
                   w.CutWater_Reason, w.Valve, w.Plan_CutWate_rTime, NULL,
                   NULL, NULL, NULL
              FROM work_watersupply w
             WHERE w.Code IS NOT NULL
            UNION ALL
            SELECT '3', '设施维护', CAST(q.RepairForm_ID AS CHAR),
                   q.Code, q.Addr, q.Addr_X, q.Addr_Y,
                   q.Event_Level, q.Task_State,
                   q.Send_Time, q.Sender, q.`Operator`,
                   q.Finish_Time, q.Repaired_Limit,
                   q.Accid_Desc, q.Event_ID, q.Batch_Num, q.Update_Time, NULL,
                   q.Is_Cut, q.Plan_End_Time,
                   NULL, NULL,
                   NULL, NULL, NULL, NULL, NULL, NULL, NULL
              FROM work_equip q
             WHERE q.Code IS NOT NULL
            UNION ALL
            SELECT '4', '漏点定位', CAST(x.Location_ID AS CHAR),
                   x.Code, x.Location_Addr, x.Location_Addr_X, x.Location_Addr_Y,
                   NULL, x.Task_State,
                   x.Send_Time, x.Sender, x.`Operator`,
                   x.Finish_Time, NULL,
                   COALESCE(NULLIF(x.Location_Result, ''), x.Precise_Position),
                   x.Event_ID, x.Batch_Num, NULL, NULL,
                   NULL, NULL,
                   NULL, NULL,
                   NULL, NULL, NULL, NULL, NULL, NULL, NULL
              FROM work_location x
             WHERE x.Code IS NOT NULL
            UNION ALL
            SELECT '6', '违章跑水', CAST(i.RiunWateForm_ID AS CHAR),
                   i.Code, i.Addr, i.Addr_X, i.Addr_Y,
                   i.Event_Level, i.Task_State,
                   i.Send_Time, i.Sender, i.`operator`,
                   i.Finish_Time, i.LimitTime,
                   i.Acc_Desc, i.Event_ID, i.Batch_Num, i.Update_Time, NULL,
                   NULL, i.Plan_End_Time,
                   NULL, NULL,
                   NULL, NULL, NULL, NULL, NULL, NULL, NULL
              FROM work_illrunwater i
             WHERE i.Code IS NOT NULL
            UNION ALL
            SELECT '7', '测漏任务单', CAST(t7.Leak_Task_ID AS CHAR),
                   t7.Code, NULL, NULL, NULL, NULL,
                   (SELECT Param_Code FROM systemparam WHERE Param_Type='TASKSTATUS' AND Value = t7.Task_Status LIMIT 1),
                   COALESCE(t7.allot_Time, t7.leak_task_create_time),
                   p7.Plan_Man, t7.Leak_Man_ID,
                   t7.finish_Time, NULL,
                   -- 手册 5.2.4.2 只读区「侧漏内容 / 测漏对象」：前者用 description，
                   -- 后者单独投影 planTarget（leakplan.Leak_Target）
                   p7.Leak_Content, NULL, NULL, NULL, t7.Leak_Plan_ID,
                   NULL, NULL,
                   -- 只读区「开始时间 / 结束时间 / 月份」都取自计划表，任务行本身没有周期列
                   p7.Plan_Begin_Time, p7.Plan_End_Time,
                   NULL, NULL, NULL, p7.Plan_Month,
                   NULL, p7.Leak_Target, NULL
              FROM leaktask t7
              JOIN leakplan p7 ON p7.Leak_Plan_ID = t7.Leak_Plan_ID
             WHERE t7.Code IS NOT NULL
            UNION ALL
            SELECT '8', '设施维护计划', CAST(t8.Equip_Task_ID AS CHAR),
                   t8.Code, NULL, NULL, NULL, NULL,
                   (SELECT Param_Code FROM systemparam WHERE Param_Type='TASKSTATUS' AND Value = t8.Task_Status LIMIT 1),
                   COALESCE(t8.allot_Time, t8.equip_task_create_time),
                   p8.Plan_Man, t8.Equip_Man_Id,
                   t8.finish_Time, NULL,
                   p8.Equip_Content, NULL, NULL, NULL, t8.Equip_Plan_ID,
                   -- 20/21 位是 isCutWater / expectEndTime，计划任务没有这两个工单列。
                   -- 少了这两个占位会让后面的计划起止整体错位两列，且 UNION 列数比其它分支少 2。
                   NULL, NULL,
                   -- 手册 5.2.3.3 回填区的「开始时间 / 结束时间」= 计划的计划周期；
                   -- equiptask 没有计划起止列，只能从 equipplan 取
                   p8.Plan_Begin_Time, p8.Plan_End_Time,
                   NULL, NULL, NULL,
                   -- 只读区的「养护月份」= equipplan.Plan_Month
                   p8.Plan_Month,
                   NULL, NULL, NULL
              FROM equiptask t8
              JOIN equipplan p8 ON p8.Equip_Plan_ID = t8.Equip_Plan_ID
             WHERE t8.Code IS NOT NULL
            UNION ALL
            SELECT '9', '巡检工单', CAST(t9.Routing_Task_ID AS CHAR),
                   t9.Code, NULL, NULL, NULL, NULL,
                   t9.Task_Status,
                   t9.task_create_time,
                   p9.Routing_Man, COALESCE(t9.Routing_Man, t9.`Operator`),
                   t9.task_end_time, NULL,
                   (SELECT sp.Value FROM systemparam sp
                     WHERE sp.Param_Type = 'ROUTING_TYPE' AND sp.Param_Code = p9.Routing_Type LIMIT 1),
                   NULL, NULL, NULL, t9.Routing_Plan_ID,
                   NULL, NULL,
                   COALESCE(t9.Plan_Begin_Time, p9.Plan_Begin_Time) AS planBeginTime,
                   COALESCE(t9.Plan_End_Time, p9.Plan_End_Time)     AS planEndTime,
                   NULL, NULL, NULL, NULL, NULL, NULL, t9.task_start_time
              FROM routingtask t9
              JOIN routingplan p9 ON p9.Routing_Plan_ID = t9.Routing_Plan_ID
             WHERE t9.Code IS NOT NULL
            """;

    private static final String SELECT_COLS = """
            t.taskType, t.taskTypeName, t.taskId, t.code,
            COALESCE(NULLIF(t.addr, ''), e.Event_Addr)          AS addr,
            COALESCE(t.lon, e.Event_Addr_X)                      AS lon,
            COALESCE(t.lat, e.Event_Addr_Y)                      AS lat,
            t.eventLevel, t.taskState, d.v                       AS taskStateName,
            DATE_FORMAT(t.sendTime,  '%Y-%m-%d %H:%i:%s')        AS sendTime,
            t.sender, su.REALNAME                                AS senderName, t.operator,
            -- 标量子查询而非 join：真库 SYS_USER.ID 不唯一（同一 ID 多行），
            -- join 会把一条任务放大成多行、分页 total 错乱（见「当前可联调服务清单」同名坑）
            (SELECT u.REALNAME FROM sys_user u WHERE u.ID = t.operator LIMIT 1) AS operatorName,
            DATE_FORMAT(t.limitTime, '%Y-%m-%d %H:%i:%s')        AS limitTime,
            t.isCutWater,
            DATE_FORMAT(t.expectEndTime, '%Y-%m-%d %H:%i:%s')    AS expectEndTime,
            DATE_FORMAT(t.finishTime,'%Y-%m-%d %H:%i:%s')        AS finishTime,
            t.description, t.eventId, t.batchNum, t.planId,
            DATE_FORMAT(t.planBeginTime, '%Y-%m-%d %H:%i:%s')   AS planBeginTime,
            DATE_FORMAT(t.planEndTime,   '%Y-%m-%d %H:%i:%s')   AS planEndTime,
            DATE_FORMAT(t.taskStartTime, '%Y-%m-%d %H:%i:%s')   AS taskStartTime,
            t.stopReason, t.valveInfo,
            DATE_FORMAT(t.planCutWaterTime, '%Y-%m-%d %H:%i:%s') AS planCutWaterTime,
            t.maintainMonth,
            t.limitHours, t.planTarget,
            ROUND(UNIX_TIMESTAMP(t.updateTime) * 1000)          AS version
            """;

    private static final String FROM_JOINS = " FROM (" + UNION_SOURCE + ") t "
            + " LEFT JOIN event e ON e.Event_ID = t.eventId "
            + " LEFT JOIN (SELECT Param_Code AS c, Value AS v FROM systemparam WHERE Param_Type='TASKSTATUS') d"
            + "        ON d.c = t.taskState "
            + " LEFT JOIN sys_user su ON su.ID = t.sender ";

    private static final java.util.Map<String, String> SORT_WHITELIST = java.util.Map.of(
            "sendTime", "t.sendTime",
            "taskState", "t.taskState",
            "limitTime", "t.limitTime");

    private final NamedParameterJdbcTemplate named;

    public JdbcTaskQuery(ObjectProvider<JdbcTemplate> jdbcProvider) {
        JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        this.named = jdbc == null ? null : new NamedParameterJdbcTemplate(jdbc);
    }

    @Override
    public boolean available() {
        return named != null;
    }

    @Override
    public PageResult<TaskSummary> query(TaskQuery q) {
        if (named == null) {
            return new PageResult<>(0L, q.page(), q.size(), List.of());
        }

        StringBuilder where = new StringBuilder(" WHERE t.operator = :userId ");
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("userId", q.userId());

        if (q.scope() != null && q.scope().states() != null && !q.scope().states().isEmpty()) {
            where.append(" AND t.taskState IN (:states) ");
            params.addValue("states", q.scope().states());
        }

        if (q.taskTypes() != null && !q.taskTypes().isEmpty()) {
            where.append(" AND t.taskType IN (:types) ");
            params.addValue("types", q.taskTypes());
        }

        if (q.since() != null && q.since() > 0) {
            where.append(" AND GREATEST(COALESCE(t.sendTime, :epoch), COALESCE(t.finishTime, :epoch)) > :since ");
            params.addValue("epoch", Timestamp.valueOf("1970-01-01 00:00:00"));
            params.addValue("since", new Timestamp(q.since()));
        }

        if (q.sendFrom() != null && q.sendFrom() > 0) {
            where.append(" AND t.sendTime >= :sendFrom ");
            params.addValue("sendFrom", new Timestamp(q.sendFrom()));
        }
        if (q.sendTo() != null && q.sendTo() > 0) {
            where.append(" AND t.sendTime <= :sendTo ");
            params.addValue("sendTo", new Timestamp(q.sendTo()));
        }

        if (q.finishFrom() != null && q.finishFrom() > 0) {
            where.append(" AND t.finishTime >= :finishFrom ");
            params.addValue("finishFrom", new Timestamp(q.finishFrom()));
        }
        if (q.finishTo() != null && q.finishTo() > 0) {
            where.append(" AND t.finishTime <= :finishTo ");
            params.addValue("finishTo", new Timestamp(q.finishTo()));
        }

        if (q.keyword() != null && !q.keyword().isBlank()) {
            where.append(" AND (t.code LIKE :kw OR t.addr LIKE :kw OR t.description LIKE :kw) ");
            params.addValue("kw", "%" + q.keyword().trim() + "%");
        }

        String whereSql = where.toString();

        Long total = named.queryForObject("SELECT COUNT(*) " + FROM_JOINS + whereSql, params, Long.class);

        String orderCol = SORT_WHITELIST.getOrDefault(
                q.sort() == null ? "sendTime" : q.sort().trim(), "t.sendTime");
        String sql = "SELECT " + SELECT_COLS + FROM_JOINS + whereSql
                + " ORDER BY " + orderCol + " DESC, t.taskId ASC"
                + " LIMIT :limit OFFSET :offset";

        params.addValue("limit", q.size());
        params.addValue("offset", (long) (q.page() - 1) * q.size());

        List<TaskSummary> list = named.query(sql, params, rowMapper());
        return new PageResult<>(total == null ? 0L : total, q.page(), q.size(), list);
    }

    private static RowMapper<TaskSummary> rowMapper() {
        return (ResultSet rs, int rowNum) -> new TaskSummary(
                rs.getString("taskType"),
                rs.getString("taskTypeName"),
                rs.getString("taskId"),
                rs.getString("code"),
                rs.getString("addr"),
                getDouble(rs, "lon"),
                getDouble(rs, "lat"),
                rs.getString("eventLevel"),
                rs.getString("taskState"),
                rs.getString("taskStateName"),
                rs.getString("sendTime"),
                rs.getString("sender"),
                rs.getString("senderName"),
                rs.getString("operator"),
                rs.getString("operatorName"),
                rs.getString("limitTime"),
                getInt(rs, "isCutWater"),
                rs.getString("expectEndTime"),
                rs.getString("finishTime"),
                rs.getString("description"),
                rs.getString("eventId"),
                rs.getString("batchNum"),

                rs.getString("planId"),
                rs.getString("planBeginTime"),
                rs.getString("planEndTime"),
                rs.getString("taskStartTime"),
                rs.getString("stopReason"),
                rs.getString("valveInfo"),
                rs.getString("planCutWaterTime"),
                rs.getString("maintainMonth"),
                getInt(rs, "limitHours"),
                rs.getString("planTarget"),

                versionOf(rs));
    }

    private static Long versionOf(ResultSet rs) throws SQLException {
        long v = rs.getLong("version");
        return rs.wasNull() ? null : v;
    }

    private static Double getDouble(ResultSet rs, String col) throws SQLException {
        double v = rs.getDouble(col);
        return rs.wasNull() ? null : v;
    }

    private static Integer getInt(ResultSet rs, String col) throws SQLException {
        Object v = rs.getObject(col);
        return v == null ? null : ((Number) v).intValue();
    }

    @Override
    public TaskMapInfo mapInfo(String taskId) {
        if (named == null || taskId == null || taskId.isBlank()) {
            return null;
        }
        String sql = """
                SELECT t.Routing_Task_ID                                       AS taskId,
                       t.Code                                                  AS code,
                       t.Routing_Plan_ID                                       AS planId,
                       -- 派单人/执行人的口径必须与列表一致：巡检工单实际派在 Routing_Man，
                       -- Operator 列 38 条全为 NULL，只用 Operator 会把人人都判成"无权查看"
                       COALESCE(t.Routing_Man, t.`Operator`)                    AS operator,
                       d.v                                                     AS execState,
                       DATE_FORMAT(t.task_create_time, '%Y-%m-%d %H:%i:%s')    AS arrangeTime,
                       DATE_FORMAT(t.task_start_time,  '%Y-%m-%d %H:%i:%s')    AS taskStartTime,
                       DATE_FORMAT(t.task_end_time,    '%Y-%m-%d %H:%i:%s')    AS taskEndTime,
                       DATE_FORMAT(COALESCE(t.Plan_Begin_Time, p.Plan_Begin_Time),
                                   '%Y-%m-%d %H:%i:%s')                        AS planBeginTime,
                       DATE_FORMAT(COALESCE(t.Plan_End_Time, p.Plan_End_Time),
                                   '%Y-%m-%d %H:%i:%s')                        AS planEndTime,
                       p.Routing_Area                                          AS routingArea,
                       p.Routing_Line                                          AS routingLine,
                       p.map_Scope                                             AS mapScope
                  FROM routingtask t
                  LEFT JOIN routingplan p ON p.Routing_Plan_ID = t.Routing_Plan_ID
                  -- 状态名走与列表同一张字典（routingtask.Task_Status 存的是码）；
                  -- 用 join 而不是标量子查询：子查询在多语句/长连接下会额外往返，
                  -- 云端库上偶发读超时
                  LEFT JOIN (SELECT Param_Code AS c, Value AS v FROM systemparam
                              WHERE Param_Type = 'TASKSTATUS') d ON d.c = t.Task_Status
                 WHERE t.Routing_Task_ID = :taskId
                """;
        List<TaskMapInfo> rows = named.query(sql, new MapSqlParameterSource("taskId", taskId),
                (rs, rowNum) -> {
                    String mapScope = rs.getString("mapScope");
                    return new TaskMapInfo(
                            "9",
                            rs.getString("taskId"),
                            rs.getString("code"),
                            rs.getString("planId"),
                            rs.getString("operator"),
                            rs.getString("execState"),
                            rs.getString("arrangeTime"),
                            rs.getString("taskStartTime"),
                            rs.getString("taskEndTime"),
                            rs.getString("planBeginTime"),
                            rs.getString("planEndTime"),
                            null,
                            null,
                            null,
                            rs.getString("routingArea"),
                            rs.getString("routingLine"),
                            RoutingMapScope.signed(mapScope),
                            RoutingMapScope.total(mapScope),
                            mapScope);
                });
        return rows.isEmpty() ? null : rows.get(0);
    }

    public static List<String> supportedTaskTypes() {
        List<String> types = new ArrayList<>();
        for (String t : new String[] {"0", "1", "2", "3", "4", "6", "7", "8", "9"}) {
            types.add(t);
        }
        return types;
    }
}
