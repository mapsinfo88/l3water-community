package com.l3water.leak.query;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("test")
public class InMemoryLeakQuery {

    @Bean
    public LeakQueryPort inMemoryLeakQueryPort() {
        return new LeakQueryPort() {

            @Override
            public List<Map<String, Object>> selectLeakPipeStates(String leaktime, String username) {
                return list(row("TaskId", "T001", "LineObjID", "L001", "LineStatus", "1",
                        "LineColor", "red", "LineWidth", "3", "LeakTime", leaktime + "-05 10:00:00"));
            }

            @Override
            public Map<String, Object> selectLeakPlanDetail(String leakPlanId) {
                if ("NO_SUCH".equals(leakPlanId)) {
                    return null;
                }

                return row("leakPlanId", leakPlanId, "planMan", "u1", "isSubmit", 3,
                        "dealCondition", "已审批", "generateTaskStatus", 1);
            }

            @Override
            public int updateLeakPlanForm(String leakPlanId, Map<String, Object> form) {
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
            public List<Map<String, Object>> selectLeakGroups() {
                return list(row("groupId", "g1", "groupName", "技术班"));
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
            public int updateLeakTaskProgress(String leakTaskId, String taskStatus,
                                              String finishRatie, String notFinishRatie,
                                              String undoneReason) {
                return 1;
            }

            @Override
            public int finishLeakTask(String leakTaskId, String taskStatus) {
                return "NO_SUCH".equals(leakTaskId) ? 0 : 1;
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
        public String taskStatusValue(String code) {
            return "已执行";
        }

        @Override
        public int insertLeakPlan(Map<String, Object> plan) {
            return plan != null && plan.get("leakPlanId") != null ? 1 : 0;
        }

        @Override
        public int updateLeakPlanFlow(String leakPlanId, Integer isSubmit, String dealCondition,
                                      Integer generateTaskStatus, String processId) {
            return leakPlanId == null ? 0 : 1;
        }

        @Override
        public int deleteLeakPlan(String leakPlanId) {
            return leakPlanId == null ? 0 : 1;
        }

        @Override
        public int updateLeakPlanApproval(String leakPlanId, Integer isSubmit, String approveReason) {
            return leakPlanId == null ? 0 : 1;
        }

        @Override
        public int insertLeakTask(String leakTaskId, String leakPlanId, int isSend, String taskStatus) {
            return leakTaskId != null && leakPlanId != null ? 1 : 0;
        }

        @Override
        public int assignLeakTask(String leakTaskId, String leakManId, String taskStatus,
                                  java.util.Date deadline) {
            return leakTaskId != null && leakManId != null ? 1 : 0;
        }

        @Override
        public ReportPage selectLeakReport(String deptId, String userId, String planMonth,
                                            int pageNo, int pageSize) {
            Map<String, Object> row = row("userId", "u1", "userName", "zhangsan", "realName", "张三",
                    "mobile", "13800000000", "planMonth", "9", "totalTasks", 10, "finishedTasks", 8);
            Map<String, Object> summary = row("total", 20, "finished", 15, "unfinished", 5);
            row.put("deptName", "技术班");
            row.put("unfinishedTasks", 2);
            row.put("planFinishRate", 80);
            row.put("lineSummary", summary);
            row.put("lines", List.of(row("lineName", "1号线", "donePoints", 9, "undonePoints", 1)));
            return new ReportPage(List.of(row), pageNo < 1 ? 1 : pageNo,
                    pageSize < 1 ? 20 : pageSize, 1L, 1);
        }

        @Override
        public PlanPage selectLeakPlans(String planMonth, String deptId, String userId, String status,
                                        String keyword, String planMan, int pageNo, int pageSize) {

            Map<String, Object> row = row("leakPlanId", "P1", "planMan", "u1", "planMonth", 9,
                    "planBeginTime", "2016-09-01", "planEndTime", "2016-09-30",
                    "planBeginTimeString", "2016-09-01", "planEndTimeString", "2016-09-30",
                    "leakArea", "城东片区", "leakLine", "1号线", "status", "draft",
                    "dealCondition", null, "processId", null, "generateTaskStatus", 0,
                    "leakTarget", "aaa", "leakContent", "tttt",
                    "approveReason", null, "mapScope", null,
                    "flowTaskId", "GT-1", "flowTaskName", "添加、修改、删除测漏计划",
                    "isSubmit", 1, "isSend", null, "createTime", "2016-08-25 10:12:00");
            boolean filtered = status != null && !status.isBlank() && !status.equals("draft");
            List<Map<String, Object>> rows = filtered ? List.of() : List.of(row);
            int pn = pageNo < 1 ? 1 : pageNo;
            int ps = pageSize < 1 ? 20 : pageSize;
            return new PlanPage(rows, pn, ps, filtered ? 0L : 1L, filtered ? 0 : 1);
        }

        @Override
        public PlanTimeline selectLeakPlanTimeline(String leakPlanId) {
            if ("NO_SUCH".equals(leakPlanId)) {
                return new PlanTimeline(leakPlanId, null, List.of());
            }
            Map<String, Object> node = row("nodeId", "T-1", "taskDefKey", "UserTask27",
                    "name", "计划提交", "assignee", "u1",
                    "startTime", "2026-11-04 10:00:00", "endTime", null);
            return new PlanTimeline(leakPlanId, "PI-TEST-1", List.of(node));
        }

        @Override
        public PlanTasks selectLeakPlanTasks(String leakPlanId) {
            if ("NO_SUCH".equals(leakPlanId)) {
                return new PlanTasks(leakPlanId, List.of());
            }
            Map<String, Object> task = row("leakTaskId", "LT-1", "leakPlanId", leakPlanId,
                    "leakManId", "u1", "leakManName", "张三", "isSend", 1,
                    "taskStatus", "已执行", "undoneReason", null,
                    "finishRatie", "76.14%", "notFinishRatie", "0%",
                    "createTime", "2026-11-05 09:00:00", "allotTime", "2026-11-05 09:10:00",
                    "finishTime", null);
            return new PlanTasks(leakPlanId, List.of(task));
        }

        @Override
        public TaskPage selectLeakTasks(String leakMan, Integer planMonth, String taskStatus,
                                        Integer isSend, int pageNo, int pageSize) {
            Map<String, Object> done = row("leakTaskId", "LT-1", "leakPlanId", "LP-1", "code", "20261105090000",
                    "planMan", "u1", "leakMan", "张三", "leakManAccount", "zhangsan",
                    "planMonth", 11, "planBeginTimeString", "2026-11-01",
                    "planEndTimeString", "2026-11-30", "leakTarget", "管网",
                    "leakContent", "日常测漏", "leakArea", "A 区", "leakLine", "1 号线",
                    "isSend", 1, "taskStatus", "已完成", "finishRatie", "100%",
                    "notFinishRatie", "0%", "undoneReason", null,
                    "createTime", "2026-11-05 09:00:00", "allotTime", "2026-11-05 09:10:00",
                    "finishTime", "2026-11-05 17:00:00", "flowTaskId", "T-1");
            Map<String, Object> todo = row("leakTaskId", "LT-2", "leakPlanId", "LP-2", "code", "20261106090000",
                    "planMan", "u1", "leakMan", null, "leakManAccount", null,
                    "planMonth", 11, "planBeginTimeString", "2026-11-02",
                    "planEndTimeString", "2026-11-28", "leakTarget", "村居",
                    "leakContent", null, "leakArea", null, "leakLine", null,
                    "isSend", 0, "taskStatus", "未分配", "finishRatie", null,
                    "notFinishRatie", null, "undoneReason", null,
                    "createTime", "2026-11-06 09:00:00", "allotTime", null,
                    "finishTime", null, "flowTaskId", "T-2");
            return new TaskPage(List.of(done, todo), 1, pageSize, 2, 1);
        }

        @Override
        public String resolveProcessInstanceId(String taskId) {

            if (taskId == null || taskId.isBlank()) {
                return null;
            }
            return "NO_SUCH".equals(taskId) ? null : "PI-TEST-1";
        }

        @Override
        public int insertCompensation(CompensationRecord r) {

            String idem = r.operationId() + "|" + r.leakPlanId() + "|" + r.leakTaskId();
            if (!COMPENSATION_KEYS.add(idem)) {
                throw new org.springframework.dao.DuplicateKeyException(
                        "Duplicate entry for key 'uk_leak_comp_idem': " + idem);
            }
            COMPENSATIONS.add(r);
            return 1;
        }

        @Override
        public ReportPage selectLeakReportEvents(String userId, String planMonth,
                                                 int pageNo, int pageSize) {
            if ("NO_SUCH".equals(userId)) {
                return new ReportPage(List.of(), pageNo, pageSize, 0L, 0);
            }
            Map<String, Object> ev = row("eventId", "0ebe738b000000c0",
                    "eventTime", "2016-07-22 02:36:17.807",
                    "eventAddr", "康乐路与人民路交叉口",
                    "eventDes", "路面漏水",
                    "reportTime", "2016-07-22 02:36:17.807",
                    "userId", "u1", "userName", "zhangpeng",
                    "leakPlanId", null, "planLink", "unavailable");
            return new ReportPage(List.of(ev), pageNo, pageSize, 1L, 1);
        }

        @Override
        public List<Map<String, Object>> selectLeakReportExportRows(String deptId, String userId,
                                                                    String planMonth) {
            if ("NO_SUCH".equals(userId) || "NO_SUCH".equals(deptId)) {
                return List.of();
            }
            return List.of(row("userId", "u1", "userName", "zhangpeng", "realName", "张三",
                    "mobile", "13800000000", "planMonth", 7, "totalTasks", 2,
                    "finishedTasks", 1, "unfinishedTasks", 1, "planFinishRate", 50,
                    "deptName", "测漏一班", "lineSummary", row(), "lines", List.of()));
        }
        };
    }

    private static final List<LeakQueryPort.CompensationRecord> COMPENSATIONS = new ArrayList<>();
    private static final java.util.Set<String> COMPENSATION_KEYS = new java.util.HashSet<>();
}
