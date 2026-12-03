package com.l3water.leak.query;

import com.l3water.leak.bpm.BpmClient;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.l3water.leak.config.LeakDbUrlPresentCondition;
import com.l3water.act.ActTaskQueryStore;
import com.l3water.act.ActRuntimeStore;

@Component
@Conditional(LeakDbUrlPresentCondition.class)
public class JdbcLeakQuery implements LeakQueryPort {

    private final JdbcTemplate jdbc;

    private final BpmClient bpm;

    private final ActRuntimeStore actRuntime;

    private final ActTaskQueryStore actQuery;

    @Autowired
    public JdbcLeakQuery(JdbcTemplate leakJdbcTemplate, BpmClient bpm) {
        this.jdbc = leakJdbcTemplate;
        this.bpm = bpm;
        this.actRuntime = new ActRuntimeStore(leakJdbcTemplate);
        this.actQuery = new ActTaskQueryStore(leakJdbcTemplate);
    }

    @Override
    public List<Map<String, Object>> selectLeakPipeStates(String leaktime, String username) {

        String sql = "select c.TaskId, c.LineObjID, c.LineStatus, c.LineColor, c.LineWidth, c.LeakTime "
                + "from clstatus c "
                + "inner join leaktask t on t.Leak_Task_ID = c.TaskId "
                + "inner join sys_user u on u.ID = t.Leak_Man_ID "
                + "where left(c.LeakTime, 7) = ? and u.UserName = ?";
        return jdbc.queryForList(sql, leaktime, username);
    }

    @Override
    public Map<String, Object> selectLeakPlanDetail(String leakPlanId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select Leak_Plan_ID, Plan_Man, Plan_Begin_Time, Plan_End_Time, Plan_Month, "
                + "Leak_Target, Leak_Content, Deal_Condition, Is_Submit, Approve_Reason, Process_ID, "
                + "Leak_Area, leak_Line, map_Scope, Generate_Task_Status, leak_plan_create_time, finish_time "
                + "from leakplan where Leak_Plan_ID = ?", leakPlanId);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> raw = rows.get(0);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("leakPlanId", raw.get("Leak_Plan_ID"));
        out.put("planMan", raw.get("Plan_Man"));
        out.put("planBeginTime", raw.get("Plan_Begin_Time"));
        out.put("planBeginTimeString", str(raw.get("Plan_Begin_Time")));
        out.put("planEndTime", raw.get("Plan_End_Time"));
        out.put("planEndTimeString", str(raw.get("Plan_End_Time")));
        out.put("planMonth", raw.get("Plan_Month"));
        out.put("leakTarget", raw.get("Leak_Target"));
        out.put("leakContent", raw.get("Leak_Content"));
        out.put("dealCondition", raw.get("Deal_Condition"));
        out.put("isSubmit", raw.get("Is_Submit"));
        out.put("approveReason", raw.get("Approve_Reason"));
        out.put("processId", raw.get("Process_ID"));
        out.put("leakArea", raw.get("Leak_Area"));
        out.put("leakLine", raw.get("leak_Line"));
        out.put("mapScope", raw.get("map_Scope"));
        out.put("generateTaskStatus", raw.get("Generate_Task_Status"));
        out.put("leakPlanCreateTime", raw.get("leak_plan_create_time"));
        out.put("finishTime", raw.get("finish_time"));
        return out;
    }

    @Override
    public int updateLeakPlanForm(String leakPlanId, Map<String, Object> form) {

        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("update leakplan set Is_Submit = 1");
        for (String col : new String[] {"Plan_Man", "Plan_Begin_Time", "Plan_End_Time", "Plan_Month",
                "Leak_Target", "Leak_Content", "Leak_Area", "leak_Line", "map_Scope",
                "Deal_Condition"}) {
            String key = FORM_KEY_BY_COLUMN.get(col);
            Object v = key == null ? null : form.get(key);
            if (v != null && !String.valueOf(v).isBlank()) {
                sql.append(", ").append(col).append(" = ?");
                args.add(v);
            }
        }
        sql.append(" where Leak_Plan_ID = ?");
        args.add(leakPlanId);
        return jdbc.update(sql.toString(), args.toArray());
    }

    private static final Map<String, String> FORM_KEY_BY_COLUMN = Map.of(
            "Plan_Man", "planMan",
            "Plan_Begin_Time", "planBeginTimeString",
            "Plan_End_Time", "planEndTimeString",
            "Plan_Month", "planMonth",
            "Leak_Target", "leakTarget",
            "Leak_Content", "leakContent",
            "Leak_Area", "leakArea",
            "leak_Line", "leakLine",
            "map_Scope", "mapScope",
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
    public List<Map<String, Object>> selectLeakGroups() {

        return jdbc.queryForList(
                "select ID as groupId, GROUPNAME as groupName from sys_group "
                        + "where GROUPTYPE = 'jishuban' and (STATE is null or STATE <> '0') "
                        + "order by GROUPNAME");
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
    public int updateLeakTaskProgress(String leakTaskId, String taskStatus,
                                      String finishRatie, String notFinishRatie, String undoneReason) {
        return jdbc.update(
                "update leaktask set Task_Status = ?, finish_ratie = ?, not_finish_ratie = ?, "
                + "Undone_Reason = ? where Leak_Task_ID = ?",
                taskStatus, finishRatie, notFinishRatie, undoneReason, leakTaskId);
    }

    @Override
    public int finishLeakTask(String leakTaskId, String taskStatus) {

        return jdbc.update(
                "update leaktask set Task_Status = ?, finish_Time = now() where Leak_Task_ID = ?",
                taskStatus, leakTaskId);
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    @Override
    public int insertLeakPlan(Map<String, Object> plan) {
        return jdbc.update(
                "insert into leakplan (Leak_Plan_ID, Plan_Man, Plan_Begin_Time, Plan_End_Time, Plan_Month,"
                + " Leak_Target, Leak_Content, Leak_Area, leak_Line, map_Scope,"
                + " Is_Submit, Generate_Task_Status, leak_plan_create_time)"
                + " values (?,?,?,?,?,?,?,?,?,?,1,0,?)",
                str(plan.get("leakPlanId")), str(plan.get("planMan")),
                str(plan.get("planBeginTime")), str(plan.get("planEndTime")),
                toInt(plan.get("planMonth")), str(plan.get("leakTarget")),
                str(plan.get("leakContent")), str(plan.get("leakArea")),
                str(plan.get("leakLine")), str(plan.get("mapScope")),
                new java.sql.Timestamp(System.currentTimeMillis()));
    }

    @Override
    public int updateLeakPlanFlow(String leakPlanId, Integer isSubmit, String dealCondition,
                                  Integer generateTaskStatus, String processId) {
        StringBuilder sql = new StringBuilder("update leakplan set ");
        List<Object> args = new ArrayList<>();
        if (isSubmit != null) { sql.append("Is_Submit = ?, "); args.add(isSubmit); }
        if (dealCondition != null) { sql.append("Deal_Condition = ?, "); args.add(dealCondition); }
        if (generateTaskStatus != null) { sql.append("Generate_Task_Status = ?, "); args.add(generateTaskStatus); }
        if (processId != null) { sql.append("Process_ID = ?, "); args.add(processId); }
        if (args.isEmpty()) {
            return 0;
        }
        sql.setLength(sql.length() - 2);
        sql.append(" where Leak_Plan_ID = ?");
        args.add(leakPlanId);
        return jdbc.update(sql.toString(), args.toArray());
    }

    @Override
    public int deleteLeakPlan(String leakPlanId) {
        return jdbc.update("delete from leakplan where Leak_Plan_ID = ?", leakPlanId);
    }

    @Override
    public int updateLeakPlanApproval(String leakPlanId, Integer isSubmit, String approveReason) {

        return jdbc.update("update leakplan set Is_Submit = ?, Approve_Reason = ?, Deal_Condition = '已审批', "
                        + "Generate_Task_Status = case when Generate_Task_Status = 2 then 2 "
                        + "when ? = 3 then 1 else Generate_Task_Status end "
                        + "where Leak_Plan_ID = ?",
                isSubmit, approveReason, isSubmit, leakPlanId);
    }

    @Override
    public int insertLeakTask(String leakTaskId, String leakPlanId, int isSend, String taskStatus) {

        String code = new java.text.SimpleDateFormat("yyyyMMddHHmmss").format(new java.util.Date())
                + String.format("%03d", (int) (Math.random() * 1000));
        return jdbc.update(
                "insert into leaktask (Leak_Task_ID, Leak_Plan_ID, Code, Is_Send, Task_Status, leak_task_create_time)"
                + " values (?,?,?,?,?,?)",
                leakTaskId, leakPlanId, code, isSend, taskStatus,
                new java.sql.Timestamp(System.currentTimeMillis()));
    }

    @Override
    public int assignLeakTask(String leakTaskId, String leakManId, String taskStatus,
                              java.util.Date deadline) {
        return jdbc.update(
                "update leaktask t left join leakplan p on p.Leak_Plan_ID = t.Leak_Plan_ID"
                        + " set t.Leak_Man_ID = ?, t.Is_Send = 1, t.Task_Status = ?, t.allot_Time = ?,"
                        + " t.Deadline = coalesce(?, p.Plan_End_Time)"
                        + " where t.Leak_Task_ID = ?",
                leakManId, taskStatus, new java.sql.Timestamp(System.currentTimeMillis()),
                deadline == null ? null : new java.sql.Timestamp(deadline.getTime()), leakTaskId);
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
            from leaktask t
            join leakplan p on p.Leak_Plan_ID = t.Leak_Plan_ID
            join sys_user u on u.ID = t.Leak_Man_ID
            where 1=1
            /*FILTER*/
            group by u.ID, u.USERNAME, u.REALNAME, u.MOBILE, p.Plan_Month
            order by p.Plan_Month desc, u.ID
            """;

    @Override
    public ReportPage selectLeakReport(String deptId, String userId, String planMonth,
                                        int pageNo, int pageSize) {
        int pn = pageNo < 1 ? 1 : pageNo;
        int ps = pageSize < 1 ? 20 : Math.min(pageSize, 200);

        ReportFilter f = buildReportFilter(deptId, userId, planMonth);
        List<Object> allArgs = new ArrayList<>(f.args());

        String countSql = "select count(1) from (select u.ID from leaktask t "
                + "join leakplan p on p.Leak_Plan_ID = t.Leak_Plan_ID "
                + "join sys_user u on u.ID = t.Leak_Man_ID where 1=1 " + f.sql()
                + " group by u.ID, p.Plan_Month) x";
        Long total = jdbc.queryForObject(countSql, Long.class, allArgs.toArray());
        long totalRows = total == null ? 0L : total;

        String pageSql = REPORT_SQL.replace("/*FILTER*/", f.sql()) + " limit ? offset ?";
        List<Object> pageArgs = new ArrayList<>(allArgs);
        pageArgs.add(ps);
        pageArgs.add((long) (pn - 1) * ps);
        List<Map<String, Object>> rows = jdbc.queryForList(pageSql, pageArgs.toArray());

        int pages = totalRows == 0 ? 0 : (int) ((totalRows + ps - 1) / ps);
        return new ReportPage(enrichReportRows(rows), pn, ps, totalRows, pages);
    }

    private record ReportFilter(String sql, List<Object> args) {
    }

    private ReportFilter buildReportFilter(String deptId, String userId, String planMonth) {
        List<Object> args = new ArrayList<>();
        StringBuilder filter = new StringBuilder();
        if (userId != null && !userId.isBlank()) {
            filter.append(" and t.Leak_Man_ID = ?");
            args.add(userId);
        }
        if (planMonth != null && !planMonth.isBlank()) {

            filter.append(" and p.Plan_Month = ?");
            args.add(toInt(planMonth) != null ? toInt(planMonth) : planMonth);
        }
        if (deptId != null && !deptId.isBlank()) {

            filter.append(" and exists (select 1 from sys_group_member gm where gm.MEMBERTYPE = 'U' "
                    + "and gm.MEMBERID = t.Leak_Man_ID and gm.GROUPID = ?)");
            args.add(deptId);
        }
        return new ReportFilter(filter.toString(), args);
    }

    private List<Map<String, Object>> enrichReportRows(List<Map<String, Object>> rows) {
        Map<String, String> deptByUser = selectDeptNameByUserIds(rows);
        List<Map<String, Object>> dataList = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = new LinkedHashMap<>(r);

            row.remove("empNo");
            Object uid = r.get("userId");
            row.put("deptName", uid == null ? null : deptByUser.get(String.valueOf(uid)));

            int totalTasks = toInt(r.get("totalTasks")) == null ? 0 : toInt(r.get("totalTasks"));
            int finished = toInt(r.get("finishedTasks")) == null ? 0 : toInt(r.get("finishedTasks"));
            row.put("totalTasks", totalTasks);
            row.put("finishedTasks", finished);
            row.put("unfinishedTasks", Math.max(0, totalTasks - finished));
            row.put("planFinishRate", totalTasks == 0 ? 0 : (int) Math.round(finished * 100.0 / totalTasks));

            Map<String, Object> lines = selectLeakReportLines(String.valueOf(uid), r.get("planMonth"));
            row.put("lineSummary", lines.get("lineSummary"));
            row.put("lines", lines.get("lines"));
            dataList.add(row);
        }
        return dataList;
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

    private Map<String, Object> selectLeakReportLines(String userId, Object planMonth) {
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
                "select distinct p.Leak_Plan_ID, p.leak_Line, p.map_Scope from leaktask t "
                        + "join leakplan p on p.Leak_Plan_ID = t.Leak_Plan_ID "
                        + "where t.Leak_Man_ID = ?");
        if (pm != null) {
            sql.append(" and p.Plan_Month = ?");
            args.add(pm);
        }
        List<Map<String, Object>> plans = jdbc.queryForList(sql.toString(), args.toArray());
        for (Map<String, Object> p : plans) {
            String lineName = p.get("leak_Line") == null ? null : String.valueOf(p.get("leak_Line"));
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

    private static final String PLAN_LIST_BASE = """
            select x.* from (
              select p.Leak_Plan_ID as leakPlanId,
                     p.Plan_Man as planMan,
                     p.Plan_Month as planMonth,
                     p.Plan_Begin_Time as planBeginTime,
                     p.Plan_End_Time as planEndTime,
                     p.Leak_Area as leakArea,
                     p.leak_Line as leakLine,
                     p.Deal_Condition as dealCondition,
                     p.Process_ID as processId,
                     p.Generate_Task_Status as generateTaskStatus,
                     p.Is_Submit as isSubmit,
                     p.leak_plan_create_time as createTime,
                     p.Leak_Target as leakTarget,
                     p.Leak_Content as leakContent,
                     p.Approve_Reason as approveReason,
                     p.map_Scope as mapScope,
                     (select max(r.ID_) from act_ru_task r
                       where r.PROC_INST_ID_ = p.Process_ID) as flowTaskId,
                     (select max(r.NAME_) from act_ru_task r
                       where r.PROC_INST_ID_ = p.Process_ID) as flowTaskName,
                     (select max(t.Is_Send) from leaktask t
                       where t.Leak_Plan_ID = p.Leak_Plan_ID) as isSend,
                     (select count(1) from leaktask t
                       where t.Leak_Plan_ID = p.Leak_Plan_ID
                         and (t.finish_Time is not null or t.Task_Status in ('4','5'))) as finishedCount,
                     case
                       when p.Is_Submit = 4 then 'rejected'
                       when p.finish_time is not null then 'completed'
                       when (select count(1) from leaktask t
                               where t.Leak_Plan_ID = p.Leak_Plan_ID
                                 and (t.finish_Time is not null or t.Task_Status in ('4','5'))) > 0
                            then 'completed'
                       when (select max(t.Is_Send) from leaktask t
                               where t.Leak_Plan_ID = p.Leak_Plan_ID) = 1 then 'assigned'
                       when p.Generate_Task_Status = 2 then 'generated'
                       when p.Is_Submit = 3 then 'approved'
                       when p.Is_Submit = 2 then 'pending'
                       when p.Is_Submit = 1 then 'draft'
                       else 'unknown'
                     end as status
              from leakplan p
              where 1=1
              /*FILTER*/
            ) x
            where 1=1
            /*STATUS*/
            """;

    @Override
    public PlanPage selectLeakPlans(String planMonth, String deptId, String userId, String status,
                                    String keyword, String planMan, int pageNo, int pageSize) {
        int pn = pageNo < 1 ? 1 : pageNo;
        int ps = pageSize < 1 ? 20 : Math.min(pageSize, 200);

        List<Object> args = new ArrayList<>();
        StringBuilder filter = new StringBuilder();
        if (planMonth != null && !planMonth.isBlank()) {

            filter.append(" and p.Plan_Month = ?");
            Integer m = toInt(planMonth);
            args.add(m == null ? planMonth : m);
        }
        if (userId != null && !userId.isBlank()) {
            filter.append(" and exists (select 1 from sys_user u where u.ID = ? and u.USERNAME = p.Plan_Man)");
            args.add(userId);
        }
        if (deptId != null && !deptId.isBlank()) {
            filter.append(" and exists (select 1 from sys_group_member gm "
                    + "join sys_user u on u.ID = gm.MEMBERID and gm.MEMBERTYPE = 'U' "
                    + "where u.USERNAME = p.Plan_Man and gm.GROUPID = ?)");
            args.add(deptId);
        }
        if (planMan != null && !planMan.isBlank()) {

            filter.append(" and p.Plan_Man like concat('%', ?, '%')");
            args.add(planMan.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            filter.append(" and (p.Leak_Plan_ID like concat('%', ?, '%') "
                    + "or p.Plan_Man like concat('%', ?, '%') "
                    + "or p.Leak_Area like concat('%', ?, '%') "
                    + "or p.leak_Line like concat('%', ?, '%'))");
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
                base + " order by x.createTime desc, x.leakPlanId limit ? offset ?", pageArgs.toArray());

        List<Map<String, Object>> dataList = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = new LinkedHashMap<>(r);
            row.remove("finishedCount");
            for (String key : List.of("planBeginTime", "planEndTime", "createTime")) {
                Object v = row.get(key);
                if (v != null) {
                    row.put(key, String.valueOf(v));
                }
            }

            for (String key : List.of("planBeginTime", "planEndTime")) {
                Object v = row.get(key);
                if (v != null) {
                    String s = String.valueOf(v);
                    row.put(key.replace("Time", "TimeString"),
                            s.length() > 10 ? s.substring(0, 10) : s);
                }
            }
            dataList.add(row);
        }
        int pages = totalRows == 0 ? 0 : (int) ((totalRows + ps - 1) / ps);
        return new PlanPage(dataList, pn, ps, totalRows, pages);
    }

    @Override
    public PlanTimeline selectLeakPlanTimeline(String leakPlanId) {
        List<Map<String, Object>> plans = jdbc.queryForList(
                "select Process_ID from leakplan where Leak_Plan_ID = ?", leakPlanId);
        if (plans.isEmpty()) {
            return new PlanTimeline(leakPlanId, null, List.of());
        }
        Object raw = plans.get(0).get("Process_ID");
        String processId = raw == null ? null : String.valueOf(raw).trim();
        if (processId == null || processId.isEmpty()) {
            return new PlanTimeline(leakPlanId, null, List.of());
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select ID_ as nodeId, TASK_DEF_KEY_ as taskDefKey, NAME_ as name, "
                + "ASSIGNEE_ as assignee, START_TIME_ as startTime, END_TIME_ as endTime "
                + "from act_hi_taskinst where PROC_INST_ID_ = ? order by START_TIME_, ID_", processId);
        List<Map<String, Object>> nodes = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            Map<String, Object> node = new LinkedHashMap<>(r);
            for (String key : List.of("startTime", "endTime")) {
                Object v = node.get(key);
                if (v != null) {
                    node.put(key, String.valueOf(v));
                }
            }
            nodes.add(node);
        }
        return new PlanTimeline(leakPlanId, processId, nodes);
    }

    @Override
    public PlanTasks selectLeakPlanTasks(String leakPlanId) {

        List<Map<String, Object>> rows = jdbc.queryForList(
                "select t.Leak_Task_ID as leakTaskId, t.Leak_Plan_ID as leakPlanId, "
                + "t.Leak_Man_ID as leakManId, u.REALNAME as leakManName, "
                + "t.Is_Send as isSend, t.Task_Status as taskStatus, t.Undone_Reason as undoneReason, "
                + "t.finish_ratie as finishRatie, t.not_finish_ratie as notFinishRatie, "
                + "t.leak_task_create_time as createTime, t.allot_Time as allotTime, "
                + "t.finish_Time as finishTime "
                + "from leaktask t left join sys_user u on u.ID = t.Leak_Man_ID "
                + "where t.Leak_Plan_ID = ? "
                + "order by t.leak_task_create_time, t.Leak_Task_ID", leakPlanId);
        List<Map<String, Object>> dataList = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = new LinkedHashMap<>(r);

            for (String key : List.of("createTime", "allotTime", "finishTime")) {
                Object v = row.get(key);
                if (v != null) {
                    row.put(key, String.valueOf(v));
                }
            }
            dataList.add(row);
        }
        return new PlanTasks(leakPlanId, dataList);
    }

    @Override
    public TaskPage selectLeakTasks(String leakMan, Integer planMonth, String taskStatus,
                                    Integer isSend, int pageNo, int pageSize) {
        int pn = Math.max(pageNo, 1);
        int ps = Math.min(Math.max(pageSize, 1), 200);
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" where 1 = 1");
        if (leakMan != null && !leakMan.isBlank()) {
            where.append(" and u.REALNAME like ?");
            args.add("%" + leakMan.trim() + "%");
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
        String from = " from leaktask t"
                + " left join leakplan p on p.Leak_Plan_ID = t.Leak_Plan_ID"
                + " left join sys_user u on u.ID = t.Leak_Man_ID";
        String select = "select t.Leak_Task_ID as leakTaskId, t.Leak_Plan_ID as leakPlanId, "
                + "t.Code as code, p.Plan_Man as planMan, "
                + "u.REALNAME as leakMan, u.USERNAME as leakManAccount, "
                + "p.Plan_Month as planMonth, "
                + "date_format(p.Plan_Begin_Time,'%Y-%m-%d') as planBeginTimeString, "
                + "date_format(p.Plan_End_Time,'%Y-%m-%d') as planEndTimeString, "
                + "p.Leak_Target as leakTarget, p.Leak_Content as leakContent, "
                + "p.Leak_Area as leakArea, p.leak_Line as leakLine, p.map_Scope as mapScope, "
                + "p.Deal_Condition as dealCondition, "
                + "t.Is_Send as isSend, t.Task_Status as taskStatus, "
                + "t.finish_ratie as finishRatie, t.not_finish_ratie as notFinishRatie, "
                + "t.Undone_Reason as undoneReason, "
                + "date_format(t.leak_task_create_time,'%Y-%m-%d %H:%i:%s') as createTime, "
                + "date_format(t.allot_Time,'%Y-%m-%d %H:%i:%s') as allotTime, "
                + "date_format(t.finish_Time,'%Y-%m-%d %H:%i:%s') as finishTime, "

                + "date_format(t.Deadline,'%Y-%m-%d %H:%i') as deadlineString, "
                + "t.Is_Delay as isDelay, t.Delay_Reason as delayReason, "
                + "(select max(r.ID_) from act_ru_task r where r.PROC_INST_ID_ = p.Process_ID) as flowTaskId"
                + from + where

                + " order by t.leak_task_create_time desc, t.Leak_Task_ID desc limit ? offset ?";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(ps);
        pageArgs.add((long) (pn - 1) * ps);
        List<Map<String, Object>> rows = jdbc.queryForList(select, pageArgs.toArray());
        Long total = jdbc.queryForObject("select count(1)" + from + where, Long.class, args.toArray());
        long totalRows = total == null ? 0L : total;
        int pages = totalRows == 0 ? 0 : (int) ((totalRows + ps - 1) / ps);
        return new TaskPage(rows, pn, ps, totalRows, pages);
    }

    @Override
    public String resolveProcessInstanceId(String taskId) {

        if (taskId == null || taskId.isBlank()) {
            return null;
        }
        return actQuery.taskProcessInstanceId(taskId);
    }

    @Override
    public int insertCompensation(CompensationRecord r) {

        return jdbc.update(
                "insert into leak_flow_compensation "
                + "(ID, OPERATION_ID, OPERATION, LEAK_PLAN_ID, LEAK_TASK_ID, FLOW_TASK_ID, "
                + "PROC_INST_ID, STATUS, REASON, OPERATOR, CREATE_TIME) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())",
                r.id(), r.operationId(), r.operation(),
                r.leakPlanId() == null ? "" : r.leakPlanId(),
                r.leakTaskId() == null ? "" : r.leakTaskId(),
                r.flowTaskId(), r.procInstId(),
                r.status() == null ? "pending" : r.status(),
                r.reason(), r.operator());
    }

    @Override
    public ReportPage selectLeakReportEvents(String userId, String planMonth,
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

                + " order by coalesce(e.Create_Time, r.Report_Time) desc, r.Event_ID desc "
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

            row.put("leakPlanId", null);
            row.put("planLink", "unavailable");
            dataList.add(row);
        }
        int pages = totalRows == 0 ? 0 : (int) ((totalRows + ps - 1) / ps);
        return new ReportPage(dataList, pn, ps, totalRows, pages);
    }

    @Override
    public List<Map<String, Object>> selectLeakReportExportRows(String deptId, String userId,
                                                                String planMonth) {
        ReportFilter f = buildReportFilter(deptId, userId, planMonth);
        List<Map<String, Object>> rows = jdbc.queryForList(
                REPORT_SQL.replace("/*FILTER*/", f.sql()), f.args().toArray());
        return enrichReportRows(rows);
    }
}
