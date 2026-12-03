package com.l3water.routing.query;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.l3water.routing.bpm.BpmClient;
import com.l3water.routing.config.RoutingDbUrlPresentCondition;
import com.l3water.act.ActTaskQueryStore;
import com.l3water.act.ActRuntimeStore;

@Component
@Conditional(RoutingDbUrlPresentCondition.class)
public class JdbcRoutingQuery implements RoutingQueryPort {

    private final JdbcTemplate jdbc;

    private final BpmClient bpm;

    private final ActRuntimeStore actRuntime;

    private final ActTaskQueryStore actQuery;

    @Autowired
    public JdbcRoutingQuery(JdbcTemplate routingJdbcTemplate, BpmClient bpm) {
        this.jdbc = routingJdbcTemplate;
        this.bpm = bpm;
        this.actRuntime = new ActRuntimeStore(routingJdbcTemplate);
        this.actQuery = new ActTaskQueryStore(routingJdbcTemplate);
    }

    @Override
    public Map<String, Object> selectRoutingPlanDetail(String routingPlanId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select Routing_Plan_ID, Routing_Man, Routing_Type, Plan_Begin_Time, Plan_End_Time, "
                + "Plan_Create_Time, Deal_Condition, Is_Submit, Approve_Reason, Process_ID, "
                + "Generate_Task_Status, Routing_Area, Routing_Line, map_Scope "
                + "from routingplan where Routing_Plan_ID = ?", routingPlanId);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> raw = rows.get(0);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("routingPlanId", raw.get("Routing_Plan_ID"));
        out.put("routingMan", raw.get("Routing_Man"));
        out.put("routingType", raw.get("Routing_Type"));
        out.put("planBeginTime", raw.get("Plan_Begin_Time"));
        out.put("planBeginTimeString", str(raw.get("Plan_Begin_Time")));
        out.put("planEndTime", raw.get("Plan_End_Time"));
        out.put("planEndTimeString", str(raw.get("Plan_End_Time")));
        out.put("planCreateTime", raw.get("Plan_Create_Time"));
        out.put("planCreateTimeString", str(raw.get("Plan_Create_Time")));
        out.put("dealCondition", raw.get("Deal_Condition"));
        out.put("isSubmit", raw.get("Is_Submit"));
        out.put("approveReason", raw.get("Approve_Reason"));
        out.put("processId", raw.get("Process_ID"));
        out.put("generateTaskStatus", raw.get("Generate_Task_Status"));
        out.put("routingArea", raw.get("Routing_Area"));
        out.put("routingLine", raw.get("Routing_Line"));
        out.put("mapScope", raw.get("map_Scope"));
        return out;
    }

    @Override
    public int updateRoutingPlanForm(String routingPlanId, Map<String, Object> form) {

        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("update routingplan set Is_Submit = 1");
        for (String col : new String[] {"Routing_Man", "Routing_Type", "Plan_Begin_Time",
                "Plan_End_Time", "Routing_Area", "Routing_Line", "Deal_Condition"}) {
            String key = FORM_KEY_BY_COLUMN.get(col);
            if (key == null || !form.containsKey(key)) {
                continue;
            }
            Object v = form.get(key);
            boolean blank = v == null || String.valueOf(v).isBlank();
            sql.append(", ").append(col).append(" = ?");
            args.add(blank ? "" : v);
        }
        sql.append(" where Routing_Plan_ID = ?");
        args.add(routingPlanId);
        return jdbc.update(sql.toString(), args.toArray());
    }

    private static final Map<String, String> FORM_KEY_BY_COLUMN = Map.of(
            "Routing_Man", "routingMan",
            "Routing_Type", "routingType",
            "Plan_Begin_Time", "planBeginTimeString",
            "Plan_End_Time", "planEndTimeString",
            "Routing_Area", "routingArea",
            "Routing_Line", "routingLine",
            "Deal_Condition", "dealCondition");

    @Override
    public List<Map<String, Object>> selectUsersByDeptId(String deptId) {

        String sql = "select distinct u.ID as id, u.REALNAME as realName, u.USERNAME as userName "
                + "from sys_post p "
                + "inner join sys_user_post up on up.POSTID = p.ID "
                + "inner join sys_user u on u.ID = up.USERID "
                + "where p.DEPTID = ?";
        return jdbc.queryForList(sql, deptId);
    }

    @Override
    public List<Map<String, Object>> selectUsersByGroupId(String groupId) {
        String sql = "select u.ID as id, u.REALNAME as realName, u.USERNAME as userName "
                + "from sys_group_member gm "
                + "inner join sys_user u on u.ID = gm.MEMBERID "
                + "where gm.GROUPID = ? and gm.MEMBERTYPE = 'U'";
        return jdbc.queryForList(sql, groupId);
    }

    @Override
    public List<Map<String, Object>> selectRoutingMans() {

        String sql = "select u.ID as id, u.REALNAME as realName, u.USERNAME as userName "
                + "from sys_group_member gm "
                + "inner join sys_user u on u.ID = gm.MEMBERID "
                + "where gm.MEMBERTYPE = 'U' and gm.GROUPID = "
                + "(select ID from sys_group where GROUPTYPE = 'jichaban' limit 1)";
        try {
            return jdbc.queryForList(sql);
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
    }

    @Override
    public List<String> selectUserGroupNames(String userId) {
        if (userId == null || userId.isBlank()) {
            return List.of();
        }
        return jdbc.query(
                "select distinct g.GROUPNAME from sys_group_member gm"
                        + " join sys_group g on g.ID = gm.GROUPID"
                        + " where gm.MEMBERID = ? and gm.MEMBERTYPE = 'U'",
                (rs, i) -> rs.getString(1), userId);
    }

    @Override
    public boolean taskExists(String taskId) {

        return actRuntime.taskExists(taskId);
    }

    @Override
    public boolean allTasksExist(List<String> taskIds) {
        for (String id : taskIds) {
            if (!taskExists(id)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public List<Map<String, Object>> selectNewRoutingXys() {

        return jdbc.queryForList("select ID, NAME, X, Y, TIME, ACCOUNT, TASK_ID from routing_xy a "
                + "where not exists (select 1 from routing_xy b "
                + "where b.ACCOUNT = a.ACCOUNT and b.TIME > a.TIME)");
    }

    @Override
    public List<Map<String, Object>> selectRoutingHistXys(String userName, String taskId,
                                                          String dateStart, String dateEnd) {
        StringBuilder sql = new StringBuilder(
                "select ID, NAME, X, Y, TIME, ACCOUNT, TASK_ID from routing_xy a where 1 = 1");
        List<Object> args = new ArrayList<>();
        if (notBlank(userName)) {
            sql.append(" and a.ACCOUNT = ?");
            args.add(userName);
        }
        if (notBlank(dateStart)) {
            sql.append(" and a.TIME >= ?");
            args.add(dateStart);
        }
        if (notBlank(dateEnd)) {
            sql.append(" and a.TIME <= ?");
            args.add(dateEnd);
        }
        if (notBlank(taskId)) {
            sql.append(" and a.TASK_ID = ?");
            args.add(taskId);
        }

        sql.append(" order by a.TIME, a.ID");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    @Override
    public int insertRoutingXys(List<Map<String, Object>> xys) {

        String withTime = "insert into routing_xy (ID, NAME, X, Y, TIME, ACCOUNT, TASK_ID) "
                + "values (?, ?, ?, ?, ?, ?, ?)";
        String withNow = "insert into routing_xy (ID, NAME, X, Y, TIME, ACCOUNT, TASK_ID) "
                + "values (?, ?, ?, ?, now(), ?, ?)";
        int saved = 0;
        for (Map<String, Object> xy : xys) {
            Object t = xy.get("time");
            if (notBlank(t)) {
                saved += jdbc.update(withTime, UUID.randomUUID().toString(),
                        str(xy.get("name")), str(xy.get("x")), str(xy.get("y")),
                        String.valueOf(t), str(xy.get("account")), str(xy.get("taskId")));
            } else {
                saved += jdbc.update(withNow, UUID.randomUUID().toString(),
                        str(xy.get("name")), str(xy.get("x")), str(xy.get("y")),
                        str(xy.get("account")), str(xy.get("taskId")));
            }
        }
        return saved;
    }

    @Override
    public int signInRoutingPlan(String routingPlanId, String mapScope) {
        return jdbc.update("update routingplan set map_Scope = ? where Routing_Plan_ID = ?",
                mapScope, routingPlanId);
    }

    @Override
    public int updateRoutingLineAndScope(String routingPlanId, String routingLine, String mapScope) {

        return jdbc.update(
                "update routingplan set Routing_Line = ?, map_Scope = ? where Routing_Plan_ID = ?",
                routingLine, mapScope, routingPlanId);
    }

    @Override
    public int updateRoutingTaskProgress(String routingTaskId, String taskStatus,
                                         String finishRatie, String notFinishRatie, String undoneReason,
                                         String planBeginTime, String planEndTime) {

        return jdbc.update(
                "update routingtask set Task_Status = ?, finish_ratie = ?, not_finish_ratie = ?, "
                + "Undone_Reason = ?, "
                + "Plan_Begin_Time = COALESCE(?, Plan_Begin_Time), "
                + "Plan_End_Time = COALESCE(?, Plan_End_Time) "
                + "where Routing_Task_ID = ?",
                taskStatus, finishRatie, notFinishRatie, undoneReason,
                planBeginTime, planEndTime, routingTaskId);
    }

    @Override
    public int updateRoutingTaskStartTime(String routingTaskId) {
        return jdbc.update("update routingtask set task_start_time = now() where Routing_Task_ID = ?",
                routingTaskId);
    }

    @Override
    public int insertRoutingPlan(Map<String, Object> plan) {

        String sql = "insert into routingplan (Routing_Plan_ID, Routing_Man, Routing_Type, "
                + "Plan_Begin_Time, Plan_End_Time, Plan_Create_Time, Routing_Area, Routing_Line, "
                + "Deal_Condition, Is_Submit, Generate_Task_Status) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, '未提交', 1, 0)";

        Object planCreateTime = timestamp(firstNotBlank(plan.get("planCreateTimeString"),
                plan.get("planCreateTime")));
        if (planCreateTime == null) {
            planCreateTime = new java.sql.Timestamp(System.currentTimeMillis());
        }
        return jdbc.update(sql, str(plan.get("routingPlanId")), str(plan.get("routingMan")),
                str(plan.get("routingType")),
                timestamp(firstNotBlank(plan.get("planBeginTimeString"), plan.get("planBeginTime"))),
                timestamp(firstNotBlank(plan.get("planEndTimeString"), plan.get("planEndTime"))),
                planCreateTime, str(plan.get("routingArea")),
                str(plan.get("routingLine")));
    }

    @Override
    public int updateRoutingPlanFlow(String routingPlanId, Integer isSubmit, String dealCondition,
                                     Integer generateTaskStatus, String processId) {
        StringBuilder sql = new StringBuilder("update routingplan set ");
        List<Object> args = new ArrayList<>();
        boolean first = true;
        if (isSubmit != null) {
            sql.append("Is_Submit = ?");
            args.add(isSubmit);
            first = false;
        }
        if (dealCondition != null) {
            sql.append(first ? "" : ", ").append("Deal_Condition = ?");
            args.add(dealCondition);
            first = false;
        }
        if (generateTaskStatus != null) {
            sql.append(first ? "" : ", ").append("Generate_Task_Status = ?");
            args.add(generateTaskStatus);
            first = false;
        }
        if (processId != null) {
            sql.append(first ? "" : ", ").append("Process_ID = ?");
            args.add(processId);
            first = false;
        }
        if (first) {
            return 0;
        }
        sql.append(" where Routing_Plan_ID = ?");
        args.add(routingPlanId);
        return jdbc.update(sql.toString(), args.toArray());
    }

    @Override
    public int deleteRoutingPlan(String routingPlanId) {
        return jdbc.update("delete from routingplan where Routing_Plan_ID = ?", routingPlanId);
    }

    @Override
    public int updateRoutingPlanApproval(String routingPlanId, Integer isSubmit, String approveReason,
                                         Integer generateTaskStatus) {
        return jdbc.update("update routingplan set Deal_Condition = '已审批', Is_Submit = ?, "
                        + "Approve_Reason = ?, Generate_Task_Status = ? where Routing_Plan_ID = ?",
                isSubmit, approveReason, generateTaskStatus, routingPlanId);
    }

    @Override
    public int insertRoutingTask(String routingTaskId, String routingPlanId, int isSend,
                                 String taskStatus, String executeTime) {
        return jdbc.update("insert into routingtask (Routing_Task_ID, Routing_Plan_ID, execute_time, "
                        + "Is_Send, Task_Status, task_create_time) values (?, ?, ?, ?, ?, now())",
                routingTaskId, routingPlanId, executeTime, isSend, taskStatus);
    }

    @Override
    public String selectAssignFlowTaskId(String routingPlanId) {
        if (routingPlanId == null || routingPlanId.isBlank()) {
            return null;
        }

        String processId = jdbc.query(
                "select Process_ID from routingplan where Routing_Plan_ID = ?",
                rs -> rs.next() ? rs.getString(1) : null, routingPlanId);
        if (processId == null || processId.isBlank()) {
            return null;
        }
        for (Map<String, Object> t : bpm.tasksByProcess(processId)) {
            if ("UserTask36".equals(t.get("taskDefKey"))) {
                Object id = t.get("taskId");
                return id == null ? null : String.valueOf(id);
            }
        }
        return null;
    }

    @Override
    public boolean isRoutingTaskAssigned(String routingTaskId) {
        if (routingTaskId == null || routingTaskId.isBlank()) {
            return false;
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select Is_Send, Routing_Man from routingtask where Routing_Task_ID = ?",
                routingTaskId);
        if (rows.isEmpty()) {
            return false;
        }
        Object isSend = rows.get(0).get("Is_Send");
        Object man = rows.get(0).get("Routing_Man");
        boolean send = isSend != null && "1".equals(String.valueOf(isSend).trim());
        boolean hasMan = man != null && !String.valueOf(man).isBlank();
        return send || hasMan;
    }

    @Override
    public int assignRoutingTask(String routingTaskId, String routingMan, String code,
                                 String taskStatus, java.util.Date deadline) {
        return jdbc.update(
                "update routingtask t left join routingplan p on p.Routing_Plan_ID = t.Routing_Plan_ID"
                        + " set t.Routing_Man = ?, t.Code = ?, t.task_start_time = now(),"
                        + " t.Is_Send = 1, t.Task_Status = ?,"
                        + " t.Deadline = coalesce(?, p.Plan_End_Time)"
                        + " where t.Routing_Task_ID = ?",
                routingMan, code, taskStatus,
                deadline == null ? null : new java.sql.Timestamp(deadline.getTime()), routingTaskId);
    }

    @Override
    public int updateRoutingTaskFinish(String routingTaskId, String finishRatie, String notFinishRatie) {
        return jdbc.update("update routingtask set task_end_time = now(), finish_ratie = ?, "
                        + "not_finish_ratie = ? where Routing_Task_ID = ?",
                finishRatie, notFinishRatie, routingTaskId);
    }

    @Override
    public int updateRoutingPlanFinish(String routingPlanId) {
        return jdbc.update("update routingplan set Plan_End_Time = now(), Deal_Condition = '完成' "
                + "where Routing_Plan_ID = ?", routingPlanId);
    }

    @Override
    public List<Map<String, Object>> selectTasksByPlan(String routingPlanId) {
        return jdbc.queryForList("select Routing_Task_ID, Routing_Plan_ID, Routing_Man, Is_Send, "
                + "Task_Status, Code, task_start_time, task_end_time from routingtask "
                + "where Routing_Plan_ID = ?", routingPlanId);
    }

    @Override
    public String selectPlanIdByTaskId(String routingTaskId) {
        List<String> ids = jdbc.queryForList("select Routing_Plan_ID from routingtask "
                + "where Routing_Task_ID = ?", String.class, routingTaskId);
        return ids.isEmpty() ? null : ids.get(0);
    }

    @Override
    public Map<String, Object> selectMobileTaskDetail(String routingPlanId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select rt.Routing_Task_ID, rt.Routing_Plan_ID, rt.Code, rt.Plan_Man, rt.Routing_Man, "
                + "rt.Routing_Type, rt.execute_time, rt.Is_Send, rt.Task_Status, rt.finish_ratie, "
                + "rt.not_finish_ratie, rt.task_create_time, rt.task_start_time, rt.task_end_time, "
                + "u.realname as Routing_Man_Name "
                + "from routingtask rt left join sys_user u on rt.Routing_Man = u.ID "
                + "where rt.Routing_Plan_ID = ? order by rt.task_create_time desc", routingPlanId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public List<Map<String, Object>> selectRoutingDayReport(String routingMan, String date) {

        StringBuilder sql = new StringBuilder(
                "select Routing_Man, USERNAME, REALNAME, DEPTNAME, PHONE, routing_date, time, map_Scope "
                        + "from routing_day_v where 1 = 1");
        List<Object> args = new ArrayList<>();
        if (notBlank(routingMan)) {
            sql.append(" and Routing_Man = ?");
            args.add(routingMan);
        }
        if (notBlank(date)) {
            sql.append(" and routing_date = ?");
            args.add(date);
        }
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    @Override
    public List<Map<String, Object>> selectRoutingMonthReport(String routingMan, String month) {

        StringBuilder sql = new StringBuilder(
                "select du.DEPTNAME, date_format(t.task_start_time,'%Y%m') as ROUTING_MONTH, "
                        + "count(distinct t.Routing_Plan_ID) as AREA_NUM, count(1) as TASK_NUM "
                        + "from routingtask t join dept_user_v du on t.Routing_Man = du.ID "
                        + "where t.task_start_time is not null");
        List<Object> args = new ArrayList<>();
        if (notBlank(routingMan)) {
            sql.append(" and t.Routing_Man = ?");
            args.add(routingMan);
        }
        if (notBlank(month)) {
            sql.append(" and date_format(t.task_start_time,'%Y%m') = ?");
            args.add(month);
        }
        sql.append(" group by du.DEPTNAME, date_format(t.task_start_time,'%Y%m') "
                + "order by ROUTING_MONTH desc, du.DEPTNAME");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    @Override
    public List<Map<String, Object>> selectRoutingDayEvents(String routingMan, String date) {

        StringBuilder sql = new StringBuilder(
                "select Report_Time, Event_Addr, Event_Des from event_day_xj_v where 1 = 1");
        List<Object> args = new ArrayList<>();
        if (notBlank(routingMan)) {
            sql.append(" and User_ID = ?");
            args.add(routingMan);
        }
        if (notBlank(date)) {
            sql.append(" and date(Report_Time) = ?");
            args.add(date);
        }
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    @Override
    public List<Map<String, Object>> selectRoutingMonthEvents(String routingMan, String month) {

        StringBuilder sql = new StringBuilder(
                "select Report_Time, Event_Addr, Event_Des from event_day_xj_v where 1 = 1");
        List<Object> args = new ArrayList<>();
        if (notBlank(routingMan)) {
            sql.append(" and User_ID = ?");
            args.add(routingMan);
        }
        if (notBlank(month)) {
            sql.append(" and date_format(Report_Time,'%Y%m') = ?");
            args.add(month);
        }
        sql.append(" order by Report_Time");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    private static boolean notBlank(Object o) {
        return o != null && !String.valueOf(o).isBlank();
    }

    private static Object timestamp(Object o) {
        if (!notBlank(o)) {
            return null;
        }
        String s = String.valueOf(o).trim();
        try {
            return java.sql.Timestamp.valueOf(s.length() == 10 ? s + " 00:00:00" : s);
        } catch (Exception e) {
            return null;
        }
    }

    private static Object firstNotBlank(Object... candidates) {
        for (Object o : candidates) {
            if (notBlank(o)) {
                return o;
            }
        }
        return null;
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static final String HIS_TRACK_SQL = """
            select rt.Routing_Task_ID as taskId,
                   rt.Routing_Plan_ID as planId,
                   rt.Code as code,
                   rt.Routing_Type as routingType,
                   rt.Routing_Man as routingMan,
                   u.USERNAME as userName,
                   u.REALNAME as realName,
                   u.MOBILE as phone,
                   rt.Plan_Begin_Time as planStart,
                   rt.Plan_End_Time as planEnd,
                   p.Plan_Begin_Time as planStartFromPlan,
                   p.Plan_End_Time as planEndFromPlan,
                   rt.task_start_time as taskStart,
                   rt.task_end_time as taskEnd,
                   rt.Task_Status as taskStatus,
                   (select count(1) from routing_xy xy where xy.TASK_ID = rt.Routing_Task_ID) as pointCount
            from routingtask rt
            join sys_user u on u.ID = rt.Routing_Man
            left join routingplan p on p.Routing_Plan_ID = rt.Routing_Plan_ID
            where rt.Task_Status in ('3','4','-4')
            /*FILTER*/
            order by rt.task_start_time desc, rt.Routing_Task_ID
            """;

    @Override
    public HisTrackPage selectHisTrack(String dateStart, String dateEnd, String deptId, String routingMan,
                                        int pageNo, int pageSize) {
        int pn = pageNo < 1 ? 1 : pageNo;
        int ps = pageSize < 1 ? 20 : Math.min(pageSize, 200);

        List<Object> args = new ArrayList<>();
        StringBuilder filter = new StringBuilder();
        if (dateStart != null && !dateStart.isBlank()) {
            filter.append(" and rt.task_start_time >= ?");
            args.add(timestamp(dateStart));
        }
        if (dateEnd != null && !dateEnd.isBlank()) {
            filter.append(" and rt.task_start_time <= ?");
            args.add(timestamp(dateEnd));
        }
        if (routingMan != null && !routingMan.isBlank()) {
            filter.append(" and rt.Routing_Man = ?");
            args.add(routingMan);
        }
        if (deptId != null && !deptId.isBlank()) {
            filter.append(" and exists (select 1 from sys_group_member gm where gm.MEMBERTYPE = 'U' "
                    + "and gm.MEMBERID = rt.Routing_Man and gm.GROUPID = ?)");
            args.add(deptId);
        }

        String sql = HIS_TRACK_SQL.replace("/*FILTER*/", filter.toString());
        List<Object> allArgs = new ArrayList<>(args);

        String countSql = "select count(1) from routingtask rt join sys_user u on u.ID = rt.Routing_Man "
                + "where rt.Task_Status in ('3','4','-4') " + filter.toString();
        Long total = jdbc.queryForObject(countSql, Long.class, allArgs.toArray());
        long totalRows = total == null ? 0L : total;

        String pageSql = sql + " limit ? offset ?";
        List<Object> pageArgs = new ArrayList<>(allArgs);
        pageArgs.add(ps);
        pageArgs.add((long) (pn - 1) * ps);
        List<Map<String, Object>> rows = jdbc.queryForList(pageSql, pageArgs.toArray());

        Map<String, String> deptByUser = selectDeptNameByUserIds(rows);
        List<Map<String, Object>> dataList = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = new LinkedHashMap<>(r);
            Object uid = r.get("routingMan");

            row.put("deptName", uid == null ? null : deptByUser.get(String.valueOf(uid)));

            row.put("planStart", fmtTime(firstNonNull(r.get("planStart"), r.get("planStartFromPlan")),
                    "yyyy-MM-dd HH:mm"));
            row.put("planEnd", fmtTime(firstNonNull(r.get("planEnd"), r.get("planEndFromPlan")),
                    "yyyy-MM-dd HH:mm"));

            row.put("taskStart", fmtTime(r.get("taskStart"), "yyyy-MM-dd HH:mm:ss"));
            row.put("taskEnd", fmtTime(r.get("taskEnd"), "yyyy-MM-dd HH:mm:ss"));
            row.remove("planStartFromPlan");
            row.remove("planEndFromPlan");
            dataList.add(row);
        }
        int pages = totalRows == 0 ? 0 : (int) ((totalRows + ps - 1) / ps);
        return new HisTrackPage(dataList, pn, ps, totalRows, pages);
    }

    private static final String PLAN_LIST_BASE = """
            select x.* from (
              select p.Routing_Plan_ID as routingPlanId,
                     p.Routing_Man as routingMan,
                     p.Routing_Type as routingType,
                     p.Plan_Begin_Time as planBeginTime,
                     p.Plan_End_Time as planEndTime,
                     p.Plan_Create_Time as createTime,
                     p.Deal_Condition as dealCondition,
                     p.Approve_Reason as approveReason,
                     p.Process_ID as processId,
                     p.Generate_Task_Status as generateTaskStatus,
                     p.Is_Submit as isSubmit,
                     p.Routing_Area as routingArea,
                     p.Routing_Line as routingLine,
                     -- 有没有画过巡检路线折线：列表页要按"资料是否齐全"上色，
                     -- 但 map_Scope 整列（几百字符 JSON）没必要下发。空串/空对象/空数组
                     -- 都算没画；不用 JSON_LENGTH 是因为历史脏数据不保证是合法 JSON，
                     -- 非法 JSON 会让 JSON_EXTRACT 直接报错把整页列表打死。
                     case
                       when p.map_Scope is null or trim(p.map_Scope) = ''
                         or trim(p.map_Scope) in ('{}', '[]') then 0
                       else 1
                     end as hasScope,
                     (select max(r.ID_) from act_ru_task r
                       where r.PROC_INST_ID_ = p.Process_ID) as flowTaskId,
                     (select max(r.NAME_) from act_ru_task r
                       where r.PROC_INST_ID_ = p.Process_ID) as flowTaskName,
                     (select count(1) from routingtask t
                       where t.Routing_Plan_ID = p.Routing_Plan_ID) as taskCount,
                     (select count(1) from routingtask t
                       where t.Routing_Plan_ID = p.Routing_Plan_ID
                         and (t.Task_Status in ('4','5') or t.task_end_time is not null)) as taskDoneCount,
                     case
                       when p.Is_Submit = 4 then 'rejected'
                       when p.Is_Submit = 3 and p.Generate_Task_Status = 2 then 'generated'
                       when p.Is_Submit = 3 then 'approved'
                       when p.Is_Submit = 2 then 'pending'
                       when p.Is_Submit = 1 then 'draft'
                       else 'unknown'
                     end as status
              from routingplan p
              where 1=1
              /*FILTER*/
            ) x
            where 1=1
            /*STATUS*/
            """;

    private static final String PLAN_SUMMARY_SQL = """
            select count(1) as total,
                   sum(case when Is_Submit = 1 then 1 else 0 end) as sDraft,
                   sum(case when Is_Submit = 2 then 1 else 0 end) as sPending,
                   sum(case when Is_Submit = 3 and (Generate_Task_Status is null or Generate_Task_Status <> 2)
                            then 1 else 0 end) as sApproved,
                   sum(case when Is_Submit = 3 and Generate_Task_Status = 2 then 1 else 0 end) as sGenerated,
                   sum(case when Is_Submit = 4 then 1 else 0 end) as sRejected
            from routingplan
            """;

    @Override
    public PlanPage selectRoutingPlans(String planMonth, String deptId, String routingMan,
                                       String routingType, String status, String keyword,
                                       String participantUserId, int pageNo, int pageSize) {
        int pn = pageNo < 1 ? 1 : pageNo;
        int ps = pageSize < 1 ? 20 : Math.min(pageSize, 200);

        List<Object> args = new ArrayList<>();
        StringBuilder filter = new StringBuilder();

        if (participantUserId != null && !participantUserId.isBlank()) {
            filter.append(" and exists (select 1 from act_hi_taskinst h"
                    + " where h.PROC_INST_ID_ = p.Process_ID and h.ASSIGNEE_ = ?)");
            args.add(participantUserId);
        }
        if (planMonth != null && !planMonth.isBlank()) {

            Integer m = toInt(planMonth);
            if (m != null && m >= 1 && m <= 12) {
                filter.append(" and month(p.Plan_Begin_Time) = ?");
                args.add(m);
            }
        }
        if (routingMan != null && !routingMan.isBlank()) {

            filter.append(" and (p.Routing_Man = ? or exists (select 1 from sys_user u "
                    + "where u.ID = ? and (u.REALNAME = p.Routing_Man or u.USERNAME = p.Routing_Man)))");
            args.add(routingMan);
            args.add(routingMan);
        }
        if (deptId != null && !deptId.isBlank()) {
            filter.append(" and exists (select 1 from sys_group_member gm "
                    + "join sys_user u on u.ID = gm.MEMBERID and gm.MEMBERTYPE = 'U' "
                    + "where u.REALNAME = p.Routing_Man and gm.GROUPID = ?)");
            args.add(deptId);
        }
        if (routingType != null && !routingType.isBlank()) {

            filter.append(" and p.Routing_Type = ?");
            args.add(routingType);
        }
        if (keyword != null && !keyword.isBlank()) {
            filter.append(" and (p.Routing_Plan_ID like concat('%', ?, '%') "
                    + "or p.Routing_Man like concat('%', ?, '%') "
                    + "or p.Routing_Area like concat('%', ?, '%') "
                    + "or p.Routing_Line like concat('%', ?, '%'))");
            for (int i = 0; i < 4; i++) {
                args.add(keyword);
            }
        }

        StringBuilder statusFilter = new StringBuilder();
        if (status != null && !status.isBlank()) {
            statusFilter.append(" and x.status = ?");
            args.add(status);
        }

        String base = PLAN_LIST_BASE
                .replace("/*FILTER*/", filter.toString())
                .replace("/*STATUS*/", statusFilter.toString());
        Object[] whereArgs = args.toArray();

        Long total = jdbc.queryForObject("select count(1) from (" + base + ") c", Long.class, whereArgs);
        long totalRows = total == null ? 0L : total;

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(ps);
        pageArgs.add((long) (pn - 1) * ps);
        List<Map<String, Object>> rows = jdbc.queryForList(
                base + " order by x.createTime desc, x.routingPlanId limit ? offset ?", pageArgs.toArray());

        List<Map<String, Object>> dataList = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = new LinkedHashMap<>(r);
            row.put("planBeginTime", fmtTime(r.get("planBeginTime"), "yyyy-MM-dd"));
            row.put("planEndTime", fmtTime(r.get("planEndTime"), "yyyy-MM-dd"));
            row.put("createTime", fmtTime(r.get("createTime"), "yyyy-MM-dd HH:mm:ss"));
            dataList.add(row);
        }
        int pages = totalRows == 0 ? 0 : (int) ((totalRows + ps - 1) / ps);
        return new PlanPage(dataList, pn, ps, totalRows, pages, selectPlanSummary());
    }

    private Map<String, Object> selectPlanSummary() {
        Map<String, Object> raw = jdbc.queryForMap(PLAN_SUMMARY_SQL);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", num(raw.get("total")));
        out.put("draft", num(raw.get("sDraft")));
        out.put("pending", num(raw.get("sPending")));
        out.put("approved", num(raw.get("sApproved")));
        out.put("generated", num(raw.get("sGenerated")));
        out.put("rejected", num(raw.get("sRejected")));
        return out;
    }

    private static long num(Object v) {
        return v == null ? 0L : ((Number) v).longValue();
    }

    @Override
    public PlanTimeline selectRoutingPlanTimeline(String routingPlanId) {
        List<Map<String, Object>> plans = jdbc.queryForList(
                "select Process_ID from routingplan where Routing_Plan_ID = ?", routingPlanId);
        if (plans.isEmpty()) {
            return new PlanTimeline(routingPlanId, null, List.of());
        }
        Object raw = plans.get(0).get("Process_ID");
        String processId = raw == null ? null : String.valueOf(raw).trim();
        if (processId == null || processId.isEmpty()) {
            return new PlanTimeline(routingPlanId, null, List.of());
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select ID_ as nodeId, TASK_DEF_KEY_ as taskDefKey, NAME_ as name, "
                + "ASSIGNEE_ as assignee, START_TIME_ as startTime, END_TIME_ as endTime "
                + "from act_hi_taskinst where PROC_INST_ID_ = ? order by START_TIME_, ID_", processId);
        List<Map<String, Object>> nodes = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            Map<String, Object> node = new LinkedHashMap<>(r);
            node.put("startTime", fmtTime(r.get("startTime"), "yyyy-MM-dd HH:mm:ss"));

            node.put("endTime", fmtTime(r.get("endTime"), "yyyy-MM-dd HH:mm:ss"));
            nodes.add(node);
        }
        return new PlanTimeline(routingPlanId, processId, nodes);
    }

    private static final Map<String, String> FALLBACK_TASK_STATUS;

    private static final Map<String, String> TASK_SUMMARY_KEY;

    static {
        Map<String, String> dict = new LinkedHashMap<>();
        dict.put("-4", "未完成");
        dict.put("-1", "已拒单");
        dict.put("0", "未分配");
        dict.put("1", "未执行");
        dict.put("2", "已接单");
        dict.put("3", "已执行");
        dict.put("4", "已完成");
        dict.put("5", "已确认");
        FALLBACK_TASK_STATUS = java.util.Collections.unmodifiableMap(dict);

        Map<String, String> keys = new LinkedHashMap<>();
        keys.put("0", "unassigned");
        keys.put("1", "notStarted");
        keys.put("2", "accepted");
        keys.put("3", "executing");
        keys.put("4", "done");
        keys.put("5", "confirmed");
        keys.put("-1", "rejected");
        keys.put("-4", "unfinished");
        TASK_SUMMARY_KEY = java.util.Collections.unmodifiableMap(keys);
    }

    private static final String TASK_LIST_BASE = """
            select x.* from (
              select t.Routing_Task_ID as routingTaskId,
                     t.Routing_Plan_ID as routingPlanId,
                     t.Code as code,
                     t.Routing_Man as routingMan,
                     -- 「巡检人员」= 真正实施的人。已派工的取派工人（UUID → 姓名），
                     -- 未派工的取计划里填的巡检人（routingplan.Routing_Man 是自由文本，
                     -- 库里混着账号与姓名两种填法，如 gaosong / 高嵩 都指同一人，原样显示）
                     coalesce(nullif(trim(u.REALNAME), ''), nullif(trim(p.Routing_Man), '')) as routingManName,
                     -- routingtask.Routing_Type 实测 102 行全为 NULL（老系统生成任务单时没填），
                     -- 计划表有值（R_3/R_5），故回落到计划侧；任务表有值时仍以任务表为准
                     coalesce(t.Routing_Type, p.Routing_Type) as routingType,
                     t.Is_Send as isSend,
                     t.Task_Status as taskStatus,
                     t.finish_ratie as finishRatie,
                     t.not_finish_ratie as notFinishRatie,
                     t.Undone_Reason as undoneReason,
                     t.Process_ID as processId,
                     t.task_create_time as taskCreateTime,
                     t.task_start_time as taskStartTime,
                     t.task_end_time as taskEndTime,
                     -- 超时两列（2026-11-19）：Deadline 由派单时从 routingplan.Plan_End_Time 派生，
                     -- Is_Delay 由 dispatch-service 的超时扫描打标（巡检任务表此前两列都没有）
                     t.Deadline as deadline,
                     t.Is_Delay as isDelay,
                     t.Delay_Reason as delayReason,
                     p.Plan_Begin_Time as planBeginTime,
                     p.Plan_End_Time as planEndTime,
                     p.Is_Submit as planIsSubmit,
                     -- 「计划安排人员」= 安排这次巡检的组长 / 调度，不是执行人。
                     -- 任务表 Plan_Man 与 Operator 实测 110 行全空，计划表也没有创建人字段，
                     -- 唯一可用的是流程实例的发起人（act_hi_procinst.START_USER_ID_）
                     flu.USERNAME as planMan,
                     flu.REALNAME as planManName,
                     -- 执行时间列存的就是「第一天 / 第二天 / 第三天」这类中文，不是日期
                     t.execute_time as executeTime,
                     -- 计划安排时间 = 计划表的创建时间（老列名，不是任务创建时间）
                     p.Plan_Create_Time as planCreateTime,
                     p.Routing_Area as routingArea,
                     -- 「巡检区域/线路」列：老实现只 join 了 Routing_Area，漏了 Routing_Line。
                     -- 实测 38 条任务里 14 条区域为空，其中 6 条线路却有值（如「公园附近巡检」），
                     -- 导致列表该列显示「—」而计划页看得到线路。两列一并带出，前端合并展示。
                     p.Routing_Line as routingLine,
                     -- 「完成情况」老系统直接渲染计划表的 Deal_Condition（已审批 / 未提交 / 完成）
                     p.Deal_Condition as dealCondition,
                     (select max(r.ID_) from act_ru_task r
                       where r.PROC_INST_ID_ = coalesce(nullif(trim(t.Process_ID), ''), p.Process_ID)) as flowTaskId
              from routingtask t
              left join routingplan p on p.Routing_Plan_ID = t.Routing_Plan_ID
              left join sys_user u on u.ID = t.Routing_Man
              -- 计划的流程发起人 = 「计划安排人员」（组长 / 调度）。
              -- 用 act_hi_procinst 而不是 bpm_process_operationdata：后者是 2016 年的迁移快照，
              -- CREATETIME 全为 NULL 且不含新系统建的计划；流程引擎表则 110 行任务全都有实例。
              -- 同一计划被重新发起时会有多条实例，取最早一次（谁最先安排的这个计划）
              left join (select z.bk, z.starter_uid
                         from (select h.BUSINESS_KEY_ as bk,
                                      h.START_USER_ID_ as starter_uid,
                                      row_number() over (partition by h.BUSINESS_KEY_
                                                         order by h.START_TIME_) as rn
                               from act_hi_procinst h
                               where h.BUSINESS_KEY_ is not null and trim(h.BUSINESS_KEY_) <> ''
                              ) z
                         where z.rn = 1
                        ) fl on fl.bk = p.Routing_Plan_ID
              -- START_USER_ID_ 多数存 user id，也有历史数据存登录名（如 l3water-ci-test-user），两路都认
              left join sys_user flu on flu.ID = fl.starter_uid or flu.USERNAME = fl.starter_uid
              where 1=1
              /*FILTER*/
            ) x
            where 1=1
            /*STATUS*/
            """;

    private static final String TASK_SUMMARY_SQL = """
            select count(1) as total,
                   sum(case when trim(Task_Status) = '0' then 1 else 0 end) as s0,
                   sum(case when trim(Task_Status) = '1' then 1 else 0 end) as s1,
                   sum(case when trim(Task_Status) = '2' then 1 else 0 end) as s2,
                   sum(case when trim(Task_Status) = '3' then 1 else 0 end) as s3,
                   sum(case when trim(Task_Status) = '4' then 1 else 0 end) as s4,
                   sum(case when trim(Task_Status) = '5' then 1 else 0 end) as s5,
                   sum(case when trim(Task_Status) = '-1' then 1 else 0 end) as sNeg1,
                   sum(case when trim(Task_Status) = '-4' then 1 else 0 end) as sNeg4
            from routingtask
            """;

    @Override
    public TaskPage selectRoutingTasks(String status, String routingMan, String dateStart, String dateEnd,
                                       String routingPlanId, String keyword, String participantUserId,
                                       int pageNo, int pageSize) {
        int pn = pageNo < 1 ? 1 : pageNo;
        int ps = pageSize < 1 ? 20 : Math.min(pageSize, 200);

        List<Object> args = new ArrayList<>();
        StringBuilder filter = new StringBuilder();

        if (participantUserId != null && !participantUserId.isBlank()) {
            filter.append(" and exists (select 1 from act_hi_taskinst h"
                    + " where h.PROC_INST_ID_ = coalesce(nullif(trim(t.Process_ID), ''), p.Process_ID)"
                    + " and h.ASSIGNEE_ = ?)");
            args.add(participantUserId);
        }
        if (routingMan != null && !routingMan.isBlank()) {

            String shown = "coalesce(nullif(trim(u.REALNAME), ''), nullif(trim(p.Routing_Man), ''))";
            filter.append(" and (").append(shown).append(" = ? or ").append(shown)
                    .append(" in (select su2.REALNAME from sys_user su2 where su2.ID = ? "
                            + "union all select su3.USERNAME from sys_user su3 where su3.ID = ?))");
            args.add(routingMan);
            args.add(routingMan);
            args.add(routingMan);
        }
        if (dateStart != null && !dateStart.isBlank()) {

            filter.append(" and t.task_start_time >= ?");
            args.add(dateStart.trim() + " 00:00:00");
        }
        if (dateEnd != null && !dateEnd.isBlank()) {
            filter.append(" and t.task_start_time <= ?");
            args.add(dateEnd.trim() + " 23:59:59");
        }
        if (routingPlanId != null && !routingPlanId.isBlank()) {

            filter.append(" and t.Routing_Plan_ID like concat('%', ?, '%')");
            args.add(routingPlanId.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            filter.append(" and (t.Routing_Task_ID like concat('%', ?, '%') "
                    + "or t.Code like concat('%', ?, '%') "
                    + "or u.REALNAME like concat('%', ?, '%'))");
            for (int i = 0; i < 3; i++) {
                args.add(keyword.trim());
            }
        }

        StringBuilder statusFilter = new StringBuilder();
        if (status != null && !status.isBlank()) {
            statusFilter.append(" and trim(x.taskStatus) = ?");
            args.add(status.trim());
        }

        String base = TASK_LIST_BASE
                .replace("/*FILTER*/", filter.toString())
                .replace("/*STATUS*/", statusFilter.toString());
        Object[] whereArgs = args.toArray();

        Long total = jdbc.queryForObject("select count(1) from (" + base + ") c", Long.class, whereArgs);
        long totalRows = total == null ? 0L : total;

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(ps);
        pageArgs.add((long) (pn - 1) * ps);
        List<Map<String, Object>> rows = jdbc.queryForList(
                base + " order by x.taskCreateTime desc, x.routingTaskId limit ? offset ?", pageArgs.toArray());

        Map<String, String> dict = taskStatusDict();
        List<Map<String, Object>> dataList = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            dataList.add(decorateTaskRow(r, dict));
        }
        int pages = totalRows == 0 ? 0 : (int) ((totalRows + ps - 1) / ps);
        return new TaskPage(dataList, pn, ps, totalRows, pages, selectTaskSummary());
    }

    @Override
    public List<Map<String, Object>> selectRoutingTasksByPlan(String routingPlanId) {

        List<Map<String, Object>> rows = jdbc.queryForList(
                TASK_LIST_BASE
                        .replace("/*FILTER*/", " and t.Routing_Plan_ID = ?")
                        .replace("/*STATUS*/", "")
                        + " order by x.taskCreateTime, x.routingTaskId",
                routingPlanId);
        Map<String, String> dict = taskStatusDict();
        List<Map<String, Object>> out = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            out.add(decorateTaskRow(r, dict));
        }
        return out;
    }

    private Map<String, Object> decorateTaskRow(Map<String, Object> r, Map<String, String> dict) {
        Map<String, Object> row = new LinkedHashMap<>(r);
        row.put("taskCreateTime", fmtTime(r.get("taskCreateTime"), "yyyy-MM-dd HH:mm:ss"));
        row.put("taskStartTime", fmtTime(r.get("taskStartTime"), "yyyy-MM-dd HH:mm:ss"));

        row.put("taskEndTime", fmtTime(r.get("taskEndTime"), "yyyy-MM-dd HH:mm:ss"));
        row.put("planBeginTime", fmtTime(r.get("planBeginTime"), "yyyy-MM-dd"));
        row.put("planEndTime", fmtTime(r.get("planEndTime"), "yyyy-MM-dd"));

        row.put("planCreateTime", fmtTime(r.get("planCreateTime"), "yyyy-MM-dd HH:mm:ss"));

        row.put("deadline", fmtTime(r.get("deadline"), "yyyy-MM-dd HH:mm"));
        Object code = r.get("taskStatus");
        String key = code == null ? "" : String.valueOf(code).trim();
        row.put("taskStatusText", dict.getOrDefault(key, key.isEmpty() ? null : "未知(" + key + ")"));
        return row;
    }

    private Map<String, String> taskStatusDict() {
        Map<String, String> out = new LinkedHashMap<>();
        try {
            for (Map<String, Object> r : jdbc.queryForList(
                    "select Param_Code as code, Value as name from systemparam "
                            + "where Param_Type = 'TASKSTATUS'")) {
                Object c = r.get("code");
                Object n = r.get("name");
                if (c != null && n != null && !String.valueOf(c).isBlank()) {
                    out.put(String.valueOf(c).trim(), String.valueOf(n).trim());
                }
            }
        } catch (Exception ignored) {

        }
        return out.isEmpty() ? FALLBACK_TASK_STATUS : out;
    }

    private Map<String, Object> selectTaskSummary() {
        Map<String, Object> raw = jdbc.queryForMap(TASK_SUMMARY_SQL);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", num(raw.get("total")));
        out.put("unassigned", num(raw.get("s0")));
        out.put("notStarted", num(raw.get("s1")));
        out.put("accepted", num(raw.get("s2")));
        out.put("executing", num(raw.get("s3")));
        out.put("done", num(raw.get("s4")));
        out.put("confirmed", num(raw.get("s5")));
        out.put("rejected", num(raw.get("sNeg1")));
        out.put("unfinished", num(raw.get("sNeg4")));
        return out;
    }

    private static String fmtTime(Object v, String pattern) {
        if (v == null) {
            return null;
        }
        if (v instanceof java.util.Date d) {
            return new java.text.SimpleDateFormat(pattern).format(d);
        }
        return String.valueOf(v);
    }

    private static Object firstNonNull(Object first, Object second) {
        return first != null ? first : second;
    }

    private static Integer toInt(String s) {
        try {
            return Integer.valueOf(s.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private Map<String, String> selectDeptNameByUserIds(List<Map<String, Object>> rows) {
        Map<String, String> out = new LinkedHashMap<>();
        if (rows.isEmpty()) {
            return out;
        }
        List<String> userIds = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Object uid = r.get("routingMan");
            if (uid != null && !String.valueOf(uid).isBlank()) {
                userIds.add(String.valueOf(uid));
            }
        }
        if (userIds.isEmpty()) {
            return out;
        }
        String in = String.join(",", java.util.Collections.nCopies(userIds.size(), "?"));
        List<Object> args = new ArrayList<>(userIds);
        List<Map<String, Object>> deptRows = jdbc.queryForList(
                "select gm.MEMBERID as userId, g.GROUPNAME as deptName from sys_group_member gm "
                        + "left join sys_group g on g.ID = gm.GROUPID "
                        + "where gm.MEMBERTYPE = 'U' and gm.MEMBERID in (" + in + ") "
                        + "and g.GROUPNAME is not null and g.GROUPNAME <> ''", args.toArray());
        for (Map<String, Object> dr : deptRows) {
            String key = String.valueOf(dr.get("userId"));
            if (!out.containsKey(key)) {
                out.put(key, dr.get("deptName") == null ? null : String.valueOf(dr.get("deptName")));
            }
        }
        return out;
    }

    @Override
    public int insertCompensation(CompensationRecord r) {

        return jdbc.update(
                "insert into routing_flow_compensation "
                + "(ID, OPERATION_ID, OPERATION, ROUTING_PLAN_ID, ROUTING_TASK_ID, FLOW_TASK_ID, "
                + "PROC_INST_ID, FLOW_VARS, STATUS, REASON, OPERATOR, CREATE_TIME) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())",
                r.id(), r.operationId(), r.operation(),
                r.routingPlanId() == null ? "" : r.routingPlanId(),
                r.routingTaskId() == null ? "" : r.routingTaskId(),
                r.flowTaskId(), r.procInstId(), r.flowVars(),
                r.status() == null ? "pending" : r.status(),
                r.reason(), r.operator());
    }

    @Override
    public String resolveProcessInstanceId(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return null;
        }

        return actQuery.taskProcessInstanceId(taskId);
    }
}
