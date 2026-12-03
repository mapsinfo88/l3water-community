package com.l3water.equip.query;

import com.l3water.equip.bpm.BpmClient;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.l3water.equip.config.EquipDbUrlPresentCondition;
import com.l3water.act.ActTaskQueryStore;
import com.l3water.act.ActRuntimeStore;

@Component
@Conditional(EquipDbUrlPresentCondition.class)
public class JdbcEquipQuery implements EquipQueryPort {

    private final JdbcTemplate jdbc;

    private final BpmClient bpm;

    private final ActRuntimeStore actRuntime;

    private final ActTaskQueryStore actQuery;

    @Autowired
    public JdbcEquipQuery(JdbcTemplate equipJdbcTemplate, BpmClient bpm) {
        this.jdbc = equipJdbcTemplate;
        this.bpm = bpm;
        this.actRuntime = new ActRuntimeStore(equipJdbcTemplate);
        this.actQuery = new ActTaskQueryStore(equipJdbcTemplate);
    }

    @Override
    public List<Map<String, Object>> selectEquipPipeStates(String equiptime, String username) {

        String sql = "select c.TaskId, c.LineObjID, c.LineStatus, c.LineColor, c.LineWidth, c.EquipTime "
                + "from eqstatus c "
                + "inner join equiptask t on t.Equip_Task_ID = c.TaskId "
                + "inner join sys_user u on u.ID = t.Equip_Man_Id "
                + "where left(c.EquipTime, 7) = ? and u.UserName = ?";
        return jdbc.queryForList(sql, equiptime, username);
    }

    @Override
    public Map<String, Object> selectEquipPlanDetail(String equipPlanId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select Equip_Plan_ID, Plan_Man, Plan_Begin_Time, Plan_End_Time, Plan_Month, "
                + "Equip_Content, Equip_Count, Deal_Condition, Is_Submit, Approve_Reason, Process_ID, "
                + "Equip_Area, equip_Line, map_Scope, Generate_Task_Status, equip_plan_create_time, finish_time "
                + "from equipplan where Equip_Plan_ID = ?", equipPlanId);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> raw = rows.get(0);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("equipPlanId", raw.get("Equip_Plan_ID"));
        out.put("planMan", raw.get("Plan_Man"));
        out.put("planBeginTime", raw.get("Plan_Begin_Time"));
        out.put("planBeginTimeString", str(raw.get("Plan_Begin_Time")));
        out.put("planEndTime", raw.get("Plan_End_Time"));
        out.put("planEndTimeString", str(raw.get("Plan_End_Time")));
        out.put("planMonth", raw.get("Plan_Month"));
        out.put("equipCount", raw.get("Equip_Count"));
        out.put("equipContent", raw.get("Equip_Content"));
        out.put("dealCondition", raw.get("Deal_Condition"));
        out.put("isSubmit", raw.get("Is_Submit"));
        out.put("approveReason", raw.get("Approve_Reason"));
        out.put("processId", raw.get("Process_ID"));
        out.put("equipArea", raw.get("Equip_Area"));
        out.put("equipLine", raw.get("equip_Line"));
        out.put("mapScope", raw.get("map_Scope"));
        out.put("generateTaskStatus", raw.get("Generate_Task_Status"));
        out.put("equipPlanCreateTime", raw.get("equip_plan_create_time"));
        out.put("finishTime", raw.get("finish_time"));
        return out;
    }

    @Override
    public int updateEquipPlanForm(String equipPlanId, Map<String, Object> form) {

        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("update equipplan set Is_Submit = 1");
        for (String col : new String[] {"Plan_Begin_Time", "Plan_End_Time", "Plan_Month",
                "Equip_Content", "Equip_Count", "Equip_Area", "equip_Line", "Deal_Condition"}) {
            String key = FORM_KEY_BY_COLUMN.get(col);
            Object v = key == null ? null : form.get(key);
            if (v != null && !String.valueOf(v).isBlank()) {
                sql.append(", ").append(col).append(" = ?");
                args.add(v);
            }
        }
        sql.append(" where Equip_Plan_ID = ?");
        args.add(equipPlanId);
        return jdbc.update(sql.toString(), args.toArray());
    }

    private static final Map<String, String> FORM_KEY_BY_COLUMN = Map.of(
            "Plan_Begin_Time", "planBeginTimeString",
            "Plan_End_Time", "planEndTimeString",
            "Plan_Month", "planMonth",
            "Equip_Content", "equipContent",
            "Equip_Count", "equipCount",
            "Equip_Area", "equipArea",
            "equip_Line", "equipLine",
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
    public int updateEquipTaskProgress(String equipTaskId, String taskStatus,
                                      String finishRatie, String notFinishRatie, String undoneReason) {
        return jdbc.update(
                "update equiptask set Task_Status = ?, finish_ratie = ?, not_finish_ratie = ?, "
                + "Undone_Reason = ? where Equip_Task_ID = ?",
                taskStatus, finishRatie, notFinishRatie, undoneReason, equipTaskId);
    }

    @Override
    public int finishEquipTask(String equipTaskId, String taskStatus) {

        return jdbc.update(
                "update equiptask set Task_Status = ?, finish_Time = now() where Equip_Task_ID = ?",
                taskStatus, equipTaskId);
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    @Override
    public int insertEquipPlan(Map<String, Object> plan) {
        return jdbc.update(
                "insert into equipplan (Equip_Plan_ID, Plan_Man, Plan_Begin_Time, Plan_End_Time, Plan_Month,"
                + " Equip_Content, Equip_Count, Equip_Area, equip_Line, map_Scope,"
                + " Is_Submit, Generate_Task_Status, equip_plan_create_time)"
                + " values (?,?,?,?,?,?,?,?,?,?,1,0,?)",
                str(plan.get("equipPlanId")), str(plan.get("planMan")),
                str(plan.get("planBeginTime")), str(plan.get("planEndTime")),
                toInt(plan.get("planMonth")), str(plan.get("equipContent")),
                str(plan.get("equipCount")), str(plan.get("equipArea")),
                str(plan.get("equipLine")), str(plan.get("mapScope")),
                new java.sql.Timestamp(System.currentTimeMillis()));
    }

    @Override
    public int updateEquipPlanFlow(String equipPlanId, Integer isSubmit, String dealCondition,
                                   Integer generateTaskStatus, String processId) {
        StringBuilder sql = new StringBuilder("update equipplan set ");
        List<Object> args = new ArrayList<>();
        if (isSubmit != null) { sql.append("Is_Submit = ?, "); args.add(isSubmit); }
        if (dealCondition != null) { sql.append("Deal_Condition = ?, "); args.add(dealCondition); }
        if (generateTaskStatus != null) { sql.append("Generate_Task_Status = ?, "); args.add(generateTaskStatus); }
        if (processId != null) { sql.append("Process_ID = ?, "); args.add(processId); }
        if (args.isEmpty()) {
            return 0;
        }
        sql.setLength(sql.length() - 2);
        sql.append(" where Equip_Plan_ID = ?");
        args.add(equipPlanId);
        return jdbc.update(sql.toString(), args.toArray());
    }

    @Override
    public int deleteEquipPlan(String equipPlanId) {
        return jdbc.update("delete from equipplan where Equip_Plan_ID = ?", equipPlanId);
    }

    @Override
    public int updateEquipPlanApproval(String equipPlanId, Integer isSubmit, String approveReason) {
        return jdbc.update("update equipplan set Is_Submit = ?, Approve_Reason = ? where Equip_Plan_ID = ?",
                isSubmit, approveReason, equipPlanId);
    }

    @Override
    public int insertEquipTask(String equipTaskId, String equipPlanId, int isSend, String taskStatus) {

        String code = new java.text.SimpleDateFormat("yyyyMMddHHmmss").format(new java.util.Date())
                + String.format("%03d", (int) (Math.random() * 1000));
        return jdbc.update(
                "insert into equiptask (Equip_Task_ID, Equip_Plan_ID, Code, Is_Send, Task_Status, equip_task_create_time)"
                + " values (?,?,?,?,?,?)",
                equipTaskId, equipPlanId, code, isSend, taskStatus,
                new java.sql.Timestamp(System.currentTimeMillis()));
    }

    @Override
    public int assignEquipTask(String equipTaskId, String equipManId, String taskStatus,
                               java.util.Date deadline) {
        return jdbc.update(
                "update equiptask t left join equipplan p on p.Equip_Plan_ID = t.Equip_Plan_ID"
                        + " set t.Equip_Man_Id = ?, t.Is_Send = 1, t.Task_Status = ?, t.allot_Time = ?,"
                        + " t.Deadline = coalesce(?, p.Plan_End_Time)"
                        + " where t.Equip_Task_ID = ?",
                equipManId, taskStatus, new java.sql.Timestamp(System.currentTimeMillis()),
                deadline == null ? null : new java.sql.Timestamp(deadline.getTime()), equipTaskId);
    }

    private static Integer toInt(Object o) {
        if (o == null || String.valueOf(o).isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
    @Override
    public String taskStatusValue(String code) {

        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "select Value from systemparam where Param_Type = 'TASKSTATUS' and Param_Code = ?", code);
            if (!rows.isEmpty() && rows.get(0).get("Value") != null) {
                return String.valueOf(rows.get(0).get("Value"));
            }
        } catch (Exception ignored) {

        }
        return "已执行";
    }

    private static final String REPORT_SQL = """
            select u.ID as userId,
                   u.USERNAME as userName,
                   u.REALNAME as realName,
                   u.MOBILE as mobile,
                   p.Plan_Month as planMonth,
                   count(1) as totalTasks,
                   sum(case when t.Task_Status in ('4','5') or t.finish_Time is not null
                            then 1 else 0 end) as finishedTasks
            from equiptask t
            join equipplan p on p.Equip_Plan_ID = t.Equip_Plan_ID
            join sys_user u on u.ID = t.Equip_Man_Id
            where 1=1
            /*FILTER*/
            group by u.ID, u.USERNAME, u.REALNAME, u.MOBILE, p.Plan_Month
            order by p.Plan_Month desc, u.ID
            """;

    @Override
    public ReportPage selectEquipReport(String deptId, String userId, String planMonth,
                                         int pageNo, int pageSize) {
        int pn = pageNo < 1 ? 1 : pageNo;
        int ps = pageSize < 1 ? 20 : Math.min(pageSize, 200);

        List<Object> args = new ArrayList<>();
        StringBuilder filter = new StringBuilder();
        if (userId != null && !userId.isBlank()) {
            filter.append(" and t.Equip_Man_Id = ?");
            args.add(userId);
        }
        if (planMonth != null && !planMonth.isBlank()) {

            filter.append(" and p.Plan_Month = ?");
            args.add(toInt(planMonth) != null ? toInt(planMonth) : planMonth);
        }
        if (deptId != null && !deptId.isBlank()) {
            filter.append(" and exists (select 1 from sys_group_member gm where gm.MEMBERTYPE = 'U' "
                    + "and gm.MEMBERID = t.Equip_Man_Id and gm.GROUPID = ?)");
            args.add(deptId);
        }

        String sql = REPORT_SQL.replace("/*FILTER*/", filter.toString());
        List<Object> allArgs = new ArrayList<>(args);

        String countSql = "select count(1) from (select u.ID from equiptask t "
                + "join equipplan p on p.Equip_Plan_ID = t.Equip_Plan_ID "
                + "join sys_user u on u.ID = t.Equip_Man_Id where 1=1 " + filter.toString()
                + " group by u.ID, p.Plan_Month) x";
        Long total = jdbc.queryForObject(countSql, Long.class, allArgs.toArray());
        long totalRows = total == null ? 0L : total;

        String pageSql = sql + " limit ? offset ?";
        List<Object> pageArgs = new ArrayList<>(allArgs);
        pageArgs.add(ps);
        pageArgs.add((long) (pn - 1) * ps);
        List<Map<String, Object>> rows = jdbc.queryForList(pageSql, pageArgs.toArray());

        Map<String, String> deptByUser = selectDeptNameByUserIds(rows);
        List<Map<String, Object>> dataList = enrichReportRows(rows, deptByUser);
        int pages = totalRows == 0 ? 0 : (int) ((totalRows + ps - 1) / ps);
        return new ReportPage(dataList, pn, ps, totalRows, pages);
    }

    private List<Map<String, Object>> enrichReportRows(List<Map<String, Object>> rows,
                                                       Map<String, String> deptByUser) {
        List<Map<String, Object>> dataList = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = new LinkedHashMap<>(r);
            Object uid = r.get("userId");
            row.put("deptName", uid == null ? null : deptByUser.get(String.valueOf(uid)));
            int totalTasks = toInt(r.get("totalTasks")) == null ? 0 : toInt(r.get("totalTasks"));
            int finished = toInt(r.get("finishedTasks")) == null ? 0 : toInt(r.get("finishedTasks"));
            row.put("totalTasks", totalTasks);
            row.put("finishedTasks", finished);
            row.put("unfinishedTasks", Math.max(0, totalTasks - finished));
            row.put("planFinishRate", totalTasks == 0 ? 0 : (int) Math.round(finished * 100.0 / totalTasks));
            Map<String, Object> lines = selectEquipReportLines(String.valueOf(uid), r.get("planMonth"));
            row.put("lineSummary", lines.get("lineSummary"));
            row.put("lines", lines.get("lines"));
            dataList.add(row);
        }
        return dataList;
    }

    private static final String PLAN_LIST_SQL = """
            select p.Equip_Plan_ID as equipPlanId,
                   p.Plan_Man as planMan,
                   p.Plan_Month as planMonth,
                   date_format(p.Plan_Begin_Time,'%Y-%m-%d') as planBeginTimeString,
                   date_format(p.Plan_End_Time,'%Y-%m-%d') as planEndTimeString,
                   p.Equip_Content as equipContent,
                   p.Equip_Count as equipCount,
                   p.Equip_Area as equipArea,
                   p.equip_Line as equipLine,
                   p.map_Scope as mapScope,
                   p.Deal_Condition as dealCondition,
                   p.Approve_Reason as approveReason,
                   p.Is_Submit as isSubmit,
                   p.Generate_Task_Status as generateTaskStatus,
                   p.Process_ID as processId,
                   (select max(r.ID_) from act_ru_task r
                     where r.PROC_INST_ID_ = p.Process_ID) as flowTaskId,
                   date_format(p.equip_plan_create_time,'%Y-%m-%d %H:%i:%s') as equipPlanCreateTime
            from equipplan p
            where 1=1
            /*FILTER*/
            """;

    @Override
    public PlanPage selectEquipPlans(String planMan, Integer planMonth,
                                     List<Integer> isSubmit, int pageNo, int pageSize) {
        int pn = Math.max(pageNo, 1);
        int ps = Math.min(Math.max(pageSize, 1), 200);
        List<Object> args = new ArrayList<>();
        StringBuilder filter = new StringBuilder();
        if (planMan != null && !planMan.isBlank()) {

            filter.append(" and p.Plan_Man like ?");
            args.add("%" + planMan.trim() + "%");
        }
        if (planMonth != null) {
            filter.append(" and p.Plan_Month = ?");
            args.add(planMonth);
        }
        if (isSubmit != null && !isSubmit.isEmpty()) {
            filter.append(" and p.Is_Submit in (")
                    .append(String.join(",", java.util.Collections.nCopies(isSubmit.size(), "?"))).append(")");
            args.addAll(isSubmit);
        }
        String base = PLAN_LIST_SQL.replace("/*FILTER*/", filter.toString());
        Long total = jdbc.queryForObject(
                "select count(1) from equipplan p where 1=1" + filter, Long.class, args.toArray());
        long totalRows = total == null ? 0L : total;

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(ps);
        pageArgs.add((long) (pn - 1) * ps);

        List<Map<String, Object>> rows = jdbc.queryForList(
                base + " order by p.equip_plan_create_time desc, p.Equip_Plan_ID desc limit ? offset ?",
                pageArgs.toArray());
        int pages = totalRows == 0 ? 0 : (int) ((totalRows + ps - 1) / ps);
        return new PlanPage(rows, pn, ps, totalRows, pages);
    }

    private static final String TASK_LIST_SQL = """
            select t.Equip_Task_ID as equipTaskId,
                   t.Equip_Plan_ID as equipPlanId,
                   t.Code as code,
                   p.Plan_Man as planMan,
                   u.REALNAME as equipMan,
                   u.USERNAME as equipManAccount,
                   p.Plan_Month as planMonth,
                   date_format(p.Plan_Begin_Time,'%Y-%m-%d') as planBeginTimeString,
                   date_format(p.Plan_End_Time,'%Y-%m-%d') as planEndTimeString,
                   p.Equip_Content as equipContent,
                   p.Equip_Count as equipCount,
                   p.Equip_Area as equipArea,
                   p.equip_Line as equipLine,
                   p.map_Scope as mapScope,
                   p.Deal_Condition as planDealCondition,
                   t.Is_Send as isSend,
                   t.Task_Status as taskStatus,
                   t.finish_ratie as finishRatie,
                   t.not_finish_ratie as notFinishRatie,
                   t.Undone_Reason as undoneReason,
                   date_format(t.equip_task_create_time,'%Y-%m-%d %H:%i:%s') as createTime,
                   date_format(t.allot_Time,'%Y-%m-%d %H:%i:%s') as allotTime,
                   date_format(t.finish_Time,'%Y-%m-%d %H:%i:%s') as finishTime,
                   date_format(t.Deadline,'%Y-%m-%d %H:%i') as deadlineString,
                   t.Is_Delay as isDelay,
                   t.Delay_Reason as delayReason,
                   (select max(r.ID_) from act_ru_task r
                     where r.PROC_INST_ID_ = p.Process_ID) as flowTaskId
            """;

    private static final String TASK_LIST_FROM = """
            from equiptask t
            left join equipplan p on p.Equip_Plan_ID = t.Equip_Plan_ID
            left join sys_user u on u.ID = t.Equip_Man_Id
            """;

    @Override
    public TaskPage selectEquipTasks(String equipMan, Integer planMonth, String taskStatus,
                                     Integer isSend, int pageNo, int pageSize) {
        int pn = Math.max(pageNo, 1);
        int ps = Math.min(Math.max(pageSize, 1), 200);
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" where 1 = 1");
        if (equipMan != null && !equipMan.isBlank()) {

            where.append(" and u.REALNAME like ?");
            args.add("%" + equipMan.trim() + "%");
        }
        if (planMonth != null) {
            where.append(" and p.Plan_Month = ?");
            args.add(planMonth);
        }
        if (taskStatus != null && !taskStatus.isBlank()) {

            where.append(" and t.Task_Status = ?");
            args.add(taskStatus.trim());
        }
        if (isSend != null) {
            where.append(" and t.Is_Send = ?");
            args.add(isSend);
        }
        Long total = jdbc.queryForObject(
                "select count(1) " + TASK_LIST_FROM + where, Long.class, args.toArray());
        long totalRows = total == null ? 0L : total;

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(ps);
        pageArgs.add((long) (pn - 1) * ps);
        List<Map<String, Object>> rows = jdbc.queryForList(TASK_LIST_SQL + TASK_LIST_FROM + where
                + " order by t.equip_task_create_time desc, t.Equip_Task_ID desc limit ? offset ?",
                pageArgs.toArray());
        int pages = totalRows == 0 ? 0 : (int) ((totalRows + ps - 1) / ps);
        return new TaskPage(rows, pn, ps, totalRows, pages);
    }

    @Override
    public PlanTasks selectEquipPlanTasks(String equipPlanId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                TASK_LIST_SQL + TASK_LIST_FROM + " where t.Equip_Plan_ID = ?"
                        + " order by t.equip_task_create_time, t.Equip_Task_ID",
                equipPlanId);
        return new PlanTasks(equipPlanId, rows);
    }

    @Override
    public List<Map<String, Object>> selectEquipGroups() {
        return jdbc.queryForList(
                "select ID as groupId, GROUPNAME as groupName from sys_group "
                        + "where GROUPTYPE = 'zhamenban' and (STATE is null or STATE <> '0') "
                        + "order by GROUPNAME");
    }

    @Override
    public ReportPage selectEquipReportEvents(String userId, String planMonth,
                                              int pageNo, int pageSize) {
        int pn = pageNo < 1 ? 1 : pageNo;
        int ps = pageSize < 1 ? 20 : Math.min(pageSize, 200);

        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" where 1=1 ");
        if (userId != null && !userId.isBlank()) {
            where.append(" and r.User_ID = ?");
            args.add(userId);
        }
        if (planMonth != null && !planMonth.isBlank()) {
            Integer m = toInt(planMonth);
            if (m == null || m < 1 || m > 12) {

                where.append(" and 1 = 0");
            } else {
                where.append(" and month(coalesce(e.Create_Time, r.Report_Time)) = ?");
                args.add(m);
            }
        }

        String base = "from event_report_ref r "
                + "left join event e on e.Event_ID = r.Event_ID "
                + "left join sys_user u on u.ID = r.User_ID " + where;

        Long total = jdbc.queryForObject("select count(1) " + base, Long.class, args.toArray());
        long totalRows = total == null ? 0L : total;

        String sql = "select r.Event_ID as eventId, "
                + "coalesce(e.Create_Time, r.Report_Time) as eventTime, "
                + "e.Event_Addr as eventAddr, e.Event_Des as eventDes, "
                + "r.Report_Time as reportTime, r.User_ID as userId, u.USERNAME as userName "
                + base

                + " order by coalesce(e.Create_Time, r.Report_Time) desc, r.Event_ID desc"
                + " limit ? offset ?";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(ps);
        pageArgs.add((long) (pn - 1) * ps);
        List<Map<String, Object>> rows = jdbc.queryForList(sql, pageArgs.toArray());

        List<Map<String, Object>> dataList = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = new LinkedHashMap<>(r);
            for (String key : List.of("eventTime", "reportTime")) {
                Object v = row.get(key);
                if (v != null) {
                    row.put(key, String.valueOf(v));
                }
            }

            row.put("equipPlanId", null);
            row.put("planLink", "unavailable");
            dataList.add(row);
        }
        int pages = totalRows == 0 ? 0 : (int) ((totalRows + ps - 1) / ps);
        return new ReportPage(dataList, pn, ps, totalRows, pages);
    }

    @Override
    public List<Map<String, Object>> selectEquipReportExportRows(String deptId, String userId,
                                                                String planMonth) {
        StringBuilder filter = new StringBuilder();
        List<Object> args = new ArrayList<>();
        if (userId != null && !userId.isBlank()) {
            filter.append(" and t.Equip_Man_Id = ?");
            args.add(userId);
        }
        if (planMonth != null && !planMonth.isBlank()) {
            filter.append(" and p.Plan_Month = ?");
            args.add(toInt(planMonth) != null ? toInt(planMonth) : planMonth);
        }
        if (deptId != null && !deptId.isBlank()) {
            filter.append(" and exists (select 1 from sys_group_member gm where gm.MEMBERTYPE = 'U' "
                    + "and gm.MEMBERID = t.Equip_Man_Id and gm.GROUPID = ?)");
            args.add(deptId);
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                REPORT_SQL.replace("/*FILTER*/", filter.toString()), args.toArray());
        return enrichReportRows(rows, selectDeptNameByUserIds(rows));
    }

    private Map<String, String> selectDeptNameByUserIds(List<Map<String, Object>> rows) {
        Map<String, String> out = new LinkedHashMap<>();
        if (rows.isEmpty()) {
            return out;
        }
        List<String> userIds = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Object uid = r.get("userId");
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

    private Map<String, Object> selectEquipReportLines(String userId, Object planMonth) {
        List<Map<String, Object>> out = new ArrayList<>();
        Map<String, Object> summary = new LinkedHashMap<>();
        int totalPoints = 0;
        int donePoints = 0;
        if (userId == null || userId.isBlank() || "null".equals(userId)) {
            summary.put("total", 0);
            summary.put("finished", 0);
            summary.put("unfinished", 0);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("lineSummary", summary);
            r.put("lines", out);
            return r;
        }
        Integer pm = toInt(planMonth);
        List<Object> args = new ArrayList<>();
        args.add(userId);
        StringBuilder sql = new StringBuilder(
                "select distinct p.Equip_Plan_ID, p.equip_Line, p.map_Scope from equiptask t "
                        + "join equipplan p on p.Equip_Plan_ID = t.Equip_Plan_ID "
                        + "where t.Equip_Man_Id = ?");
        if (pm != null) {
            sql.append(" and p.Plan_Month = ?");
            args.add(pm);
        }
        List<Map<String, Object>> plans = jdbc.queryForList(sql.toString(), args.toArray());
        for (Map<String, Object> p : plans) {
            String lineName = p.get("equip_Line") == null ? null : String.valueOf(p.get("equip_Line"));
            int done = 0;
            int total = 0;
            Object scope = p.get("map_Scope");
            if (scope != null && !String.valueOf(scope).isBlank()) {
                try {
                    com.fasterxml.jackson.databind.JsonNode node = new com.fasterxml.jackson.databind.ObjectMapper()
                            .readTree(String.valueOf(scope));
                    com.fasterxml.jackson.databind.JsonNode poly = node.get("polyline");
                    if (poly != null && poly.isArray()) {
                        total = poly.size();
                        for (com.fasterxml.jackson.databind.JsonNode pt : poly) {
                            com.fasterxml.jackson.databind.JsonNode hs = pt.get("hasSignIn");
                            com.fasterxml.jackson.databind.JsonNode st = pt.get("signInTime");
                            boolean signed = (hs != null && hs.asInt() == 1)
                                    || (st != null && !st.asText().isBlank());
                            if (signed) {
                                done++;
                            }
                        }
                    }
                    if (lineName == null || lineName.isBlank()) {
                        com.fasterxml.jackson.databind.JsonNode lp = node.get("linepoint");
                        if (lp != null && !lp.asText().isBlank()) {
                            lineName = lp.asText();
                        }
                    }
                } catch (Exception ignored) {

                }
            }
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("lineName", lineName);
            line.put("donePoints", done);
            line.put("undonePoints", Math.max(0, total - done));
            out.add(line);
            donePoints += done;
            totalPoints += total;
        }
        summary.put("total", totalPoints);
        summary.put("finished", donePoints);
        summary.put("unfinished", Math.max(0, totalPoints - donePoints));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("lineSummary", summary);
        r.put("lines", out);
        return r;
    }
}
