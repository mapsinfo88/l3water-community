package com.l3water.routing.query;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("test")
public class InMemoryRoutingQuery {

    @Bean
    public RoutingQueryPort inMemoryRoutingQueryPort() {
        return new RoutingQueryPort() {

            @Override
            public Map<String, Object> selectRoutingPlanDetail(String routingPlanId) {
                if ("NO_SUCH".equals(routingPlanId)) {
                    return null;
                }
                if ("BAD_TYPE".equals(routingPlanId)) {

                    return row("routingPlanId", routingPlanId, "routingMan", "u1", "routingType", "R_9",
                            "isSubmit", 1, "dealCondition", "已提交", "generateTaskStatus", 0,
                            "routingArea", "杨庄", "routingLine", "1 号线", "mapScope", "{\"polyline\":[]}");
                }
                if ("GENERATED".equals(routingPlanId)) {

                    return row("routingPlanId", routingPlanId, "routingMan", "u1", "routingType", "R_3",
                            "isSubmit", 3, "dealCondition", "已提交", "generateTaskStatus", 2,
                            "routingArea", "杨庄", "routingLine", "1 号线", "mapScope", "{\"polyline\":[]}");
                }
                return row("routingPlanId", routingPlanId, "routingMan", "u1", "routingType", "R_3",
                        "isSubmit", 1, "dealCondition", "已提交", "generateTaskStatus", 0,
                        "routingArea", "杨庄", "routingLine", "1 号线", "mapScope", "{\"polyline\":[]}");
            }

            @Override
            public int updateRoutingPlanForm(String routingPlanId, Map<String, Object> form) {
                return 1;
            }

            @Override
            public List<Map<String, Object>> selectUsersByDeptId(String deptId) {
                return list(row("id", "u1", "realName", "张三", "userName", "zhangsan"));
            }

            @Override
            public List<Map<String, Object>> selectUsersByGroupId(String groupId) {
                return list(row("id", "u2", "realName", "李四", "userName", "lisi"));
            }

            @Override
            public List<Map<String, Object>> selectRoutingMans() {
                return list(row("id", "u3", "realName", "王五", "userName", "wangwu"));
            }

            @Override
            public List<String> selectUserGroupNames(String userId) {

                return List.of("稽查室主任助理", "稽查室主任");
            }

            @Override
            public boolean taskExists(String taskId) {
                return taskId != null && taskId.startsWith("ok");
            }

            @Override
            public boolean allTasksExist(List<String> taskIds) {
                for (String id : taskIds) {
                    if (!taskExists(id)) {
                        return false;
                    }
                }
                return !taskIds.isEmpty();
            }

            @Override
            public List<Map<String, Object>> selectNewRoutingXys() {
                return list(row("ID", "xy1", "NAME", "张三", "X", "100.0", "Y", "200.0",
                        "TIME", "2016-08-30 13:43:18", "ACCOUNT", "zhangsan", "TASK_ID", "t1"));
            }

            @Override
            public List<Map<String, Object>> selectRoutingHistXys(String userName, String taskId,
                                                                  String dateStart, String dateEnd) {
                return list(row("ID", "xy2", "NAME", "张三", "X", "101.0", "Y", "201.0",
                        "TIME", "2016-08-30 14:00:00", "ACCOUNT", "zhangsan", "TASK_ID", "t1"));
            }

            @Override
            public int insertRoutingXys(List<Map<String, Object>> xys) {
                return xys == null ? 0 : xys.size();
            }

            @Override
            public int signInRoutingPlan(String routingPlanId, String mapScope) {
                return 1;
            }

            @Override
            public int updateRoutingLineAndScope(String routingPlanId, String routingLine, String mapScope) {
                return 1;
            }

            @Override
            public int updateRoutingTaskProgress(String routingTaskId, String taskStatus,
                                                 String finishRatie, String notFinishRatie,
                                                 String undoneReason,
                                                 String planBeginTime, String planEndTime) {
                return 1;
            }

            @Override
            public int updateRoutingTaskStartTime(String routingTaskId) {
                return 1;
            }

            @Override
            public int insertRoutingPlan(Map<String, Object> plan) {
                return 1;
            }

            @Override
            public int updateRoutingPlanFlow(String routingPlanId, Integer isSubmit, String dealCondition,
                                             Integer generateTaskStatus, String processId) {
                return 1;
            }

            @Override
            public int deleteRoutingPlan(String routingPlanId) {
                return 1;
            }

            @Override
            public int updateRoutingPlanApproval(String routingPlanId, Integer isSubmit,
                                                 String approveReason, Integer generateTaskStatus) {
                return 1;
            }

            @Override
            public int insertRoutingTask(String routingTaskId, String routingPlanId, int isSend,
                                         String taskStatus, String executeTime) {
                return 1;
            }

            @Override
            public int assignRoutingTask(String routingTaskId, String routingMan, String code,
                                         String taskStatus, java.util.Date deadline) {
                return 1;
            }

            @Override
            public String selectAssignFlowTaskId(String routingPlanId) {
                return null;
            }

            @Override
            public boolean isRoutingTaskAssigned(String routingTaskId) {
                return false;
            }

            @Override
            public int updateRoutingTaskFinish(String routingTaskId, String finishRatie,
                                               String notFinishRatie) {
                return 1;
            }

            @Override
            public int updateRoutingPlanFinish(String routingPlanId) {
                return 1;
            }

            @Override
            public List<Map<String, Object>> selectTasksByPlan(String routingPlanId) {

                return list(row("Routing_Task_ID", "rt1", "Routing_Plan_ID", routingPlanId,
                        "Routing_Man", "u1", "Is_Send", 1, "Task_Status", "1",
                        "task_start_time", "2026-10-31 09:00:00", "task_end_time", null));
            }

            @Override
            public String selectPlanIdByTaskId(String routingTaskId) {
                return "NO_SUCH".equals(routingTaskId) ? null : "P-1";
            }

            @Override
            public Map<String, Object> selectMobileTaskDetail(String routingPlanId) {
                if ("NO_SUCH".equals(routingPlanId)) {
                    return null;
                }
                return row("Routing_Task_ID", "rt1", "Routing_Plan_ID", routingPlanId,
                        "Code", "XJ20261031001", "Routing_Man", "u1", "Routing_Type", "R_3",
                        "execute_time", "第一天", "Is_Send", 1, "Task_Status", "1",
                        "Routing_Man_Name", "张三");
            }

            @Override
            public List<Map<String, Object>> selectRoutingDayReport(String routingMan, String date) {

                return list(row("Routing_Man", "u1", "USERNAME", "zhangsan", "REALNAME", "张三",
                        "DEPTNAME", "稽查室", "PHONE", "13800000000", "routing_date", "2026-11-01",
                        "time", "09:00-18:00",
                        "map_Scope", "{\"polyline\":[{\"x\":485649.12,\"y\":305622.77,"
                                + "\"hasSignIn\":\"1\",\"signInTime\":\"2026-11-01 08:55:00\"}]}"));
            }

            @Override
            public List<Map<String, Object>> selectRoutingMonthReport(String routingMan, String month) {
                return list(row("DEPTNAME", "稽查室", "ROUTING_MONTH", "202611",
                        "AREA_NUM", 22, "TASK_NUM", 42));
            }

            @Override
            public List<Map<String, Object>> selectRoutingDayEvents(String routingMan, String date) {
                return list(row("Report_Time", "2026-11-01 10:00:00",
                        "Event_Addr", "测试点", "Event_Des", "测试事件"));
            }

            @Override
            public List<Map<String, Object>> selectRoutingMonthEvents(String routingMan, String month) {
                return list(row("Report_Time", "2026-11-05 10:00:00",
                        "Event_Addr", "测试点", "Event_Des", "测试事件"));
            }

            private Map<String, Object> row(Object... kv) {
                Map<String, Object> m = new LinkedHashMap<>();
                for (int i = 0; i + 1 < kv.length; i += 2) {
                    m.put(String.valueOf(kv[i]), kv[i + 1]);
                }
                return m;
            }

            private List<Map<String, Object>> list(Map<String, Object>... rows) {
                return new ArrayList<>(List.of(rows));
            }

            @Override
            public HisTrackPage selectHisTrack(String dateStart, String dateEnd, String deptId,
                                               String routingMan, int pageNo, int pageSize) {
                Map<String, Object> row = row("taskId", "rt1", "planId", "rp1", "code", "R20160806001",
                        "routingType", "1", "routingMan", "u1", "userName", "zhangsan", "realName", "张三",
                        "phone", "13800000000", "planStart", "2016-08-06 00:00:00",
                        "planEnd", "2016-08-07 00:00:00", "taskStart", "2016-08-06 11:13:26",
                        "taskEnd", "2016-08-06 18:00:00", "taskStatus", "4", "pointCount", 12);
                row.put("deptName", "稽查室");
                return new HisTrackPage(List.of(row), pageNo < 1 ? 1 : pageNo,
                        pageSize < 1 ? 20 : pageSize, 1L, 1);
            }

            @Override
            public PlanPage selectRoutingPlans(String planMonth, String deptId, String routingMan,
                                               String routingType, String status, String keyword,
                                               String participantUserId, int pageNo, int pageSize) {

                Map<String, Object> plan = row("routingPlanId", "rp1", "routingMan", "张三",
                        "routingType", "R_3", "planBeginTime", "2016-09-01",
                        "planEndTime", "2016-09-03", "createTime", "2016-08-30 10:00:00",
                        "dealCondition", "已提交", "approveReason", null, "processId", "PI-1",
                        "generateTaskStatus", 0, "isSubmit", 2, "routingArea", "城东片区",
                        "routingLine", "管线 A", "flowTaskId", "task-1", "flowTaskName", "审批巡检计划",
                        "taskCount", 0L, "taskDoneCount", 0L, "status", "pending");
                Map<String, Object> summary = new LinkedHashMap<>();
                summary.put("total", 1L);
                summary.put("draft", 0L);
                summary.put("pending", 1L);
                summary.put("approved", 0L);
                summary.put("generated", 0L);
                summary.put("rejected", 0L);
                return new PlanPage(List.of(plan), pageNo < 1 ? 1 : pageNo,
                        pageSize < 1 ? 20 : pageSize, 1L, 1, summary);
            }

            @Override
            public PlanTimeline selectRoutingPlanTimeline(String routingPlanId) {
                Map<String, Object> node = row("nodeId", "task-1", "taskDefKey", "usertask1",
                        "name", "审批巡检计划", "assignee", "u1",
                        "startTime", "2016-08-30 10:00:00", "endTime", null);
                return new PlanTimeline(routingPlanId, "PI-1", List.of(node));
            }

            @Override
            public List<Map<String, Object>> selectRoutingTasksByPlan(String routingPlanId) {

                return List.of(taskRow("rp1"), taskRow("rp1"));
            }

            @Override
            public TaskPage selectRoutingTasks(String status, String routingMan, String dateStart,
                                               String dateEnd, String routingPlanId, String keyword,
                                               String participantUserId, int pageNo, int pageSize) {
                Map<String, Object> summary = new LinkedHashMap<>();
                summary.put("total", 2L);
                summary.put("unassigned", 2L);
                summary.put("notStarted", 0L);
                summary.put("accepted", 0L);
                summary.put("executing", 0L);
                summary.put("done", 0L);
                summary.put("confirmed", 0L);
                summary.put("rejected", 0L);
                summary.put("unfinished", 0L);

                return new TaskPage(List.of(taskRow(routingPlanId == null ? "rp1" : routingPlanId),
                                taskRow(routingPlanId == null ? "rp1" : routingPlanId)),
                        pageNo < 1 ? 1 : pageNo, pageSize < 1 ? 20 : pageSize, 2L, 1, summary);
            }

            private Map<String, Object> taskRow(String routingPlanId) {
                return row("routingTaskId", "rt1", "routingPlanId", routingPlanId, "code", null,
                        "routingMan", null, "routingManName", null, "routingType", "R_3",
                        "isSend", 0, "taskStatus", "0", "taskStatusText", "未分配",
                        "finishRatie", null, "notFinishRatie", null, "undoneReason", null,
                        "processId", "PI-1", "taskCreateTime", "2016-09-02 10:54:23",
                        "taskStartTime", null, "taskEndTime", null,
                        "planBeginTime", "2016-09-01", "planEndTime", "2016-09-03",
                        "planIsSubmit", 3, "flowTaskId", "task-1");
            }

            @Override
            public int insertCompensation(CompensationRecord rec) {

                return 1;
            }

            @Override
            public String resolveProcessInstanceId(String taskId) {
                return taskId == null || taskId.isBlank() ? null : "PI-1";
            }
        };
    }
}
