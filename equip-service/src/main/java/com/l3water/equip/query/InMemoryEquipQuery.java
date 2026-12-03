package com.l3water.equip.query;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("test")
public class InMemoryEquipQuery {

    @Bean
    public EquipQueryPort inMemoryEquipQueryPort() {
        return new EquipQueryPort() {

            @Override
            public List<Map<String, Object>> selectEquipPipeStates(String equiptime, String username) {
                return list(row("TaskId", "T001", "LineObjID", "L001", "LineStatus", "1",
                        "LineColor", "red", "LineWidth", "3", "EquipTime", equiptime + "-05 10:00:00"));
            }

            @Override
            public Map<String, Object> selectEquipPlanDetail(String equipPlanId) {
                if ("NO_SUCH".equals(equipPlanId)) {
                    return null;
                }
                return row("equipPlanId", equipPlanId, "planMan", "u1", "isSubmit", 1,
                        "dealCondition", "已提交", "generateTaskStatus", 0);
            }

            @Override
            public int updateEquipPlanForm(String equipPlanId, Map<String, Object> form) {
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
            public int updateEquipTaskProgress(String equipTaskId, String taskStatus,
                                              String finishRatie, String notFinishRatie,
                                              String undoneReason) {
                return 1;
            }

            @Override
            public int finishEquipTask(String equipTaskId, String taskStatus) {
                return "NO_SUCH".equals(equipTaskId) ? 0 : 1;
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
        public int insertEquipPlan(Map<String, Object> plan) {
            return plan != null && plan.get("equipPlanId") != null ? 1 : 0;
        }

        @Override
        public int updateEquipPlanFlow(String equipPlanId, Integer isSubmit, String dealCondition,
                                       Integer generateTaskStatus, String processId) {
            return equipPlanId == null ? 0 : 1;
        }

        @Override
        public int deleteEquipPlan(String equipPlanId) {
            return equipPlanId == null ? 0 : 1;
        }

        @Override
        public int updateEquipPlanApproval(String equipPlanId, Integer isSubmit, String approveReason) {
            return equipPlanId == null ? 0 : 1;
        }

        @Override
        public int insertEquipTask(String equipTaskId, String equipPlanId, int isSend, String taskStatus) {
            return equipTaskId != null && equipPlanId != null ? 1 : 0;
        }

        @Override
        public int assignEquipTask(String equipTaskId, String equipManId, String taskStatus,
                                   java.util.Date deadline) {
            return equipTaskId != null && equipManId != null ? 1 : 0;
        }

        @Override
        public PlanPage selectEquipPlans(String planMan, Integer planMonth,
                                         List<Integer> isSubmit, int pageNo, int pageSize) {
            Map<String, Object> plan = row("equipPlanId", "plan-1", "planMan", "张三",
                    "planBeginTimeString", "2026-11-01", "planEndTimeString", "2026-11-30",
                    "planMonth", 11, "equipContent", "管网", "equipCount", "10",
                    "dealCondition", "已提交", "isSubmit", 2, "approveReason", null,
                    "equipArea", "城市", "equipLine", "1号线", "mapScope", null,
                    "generateTaskStatus", 1, "processId", "proc-1", "flowTaskId", "task-flow-1",
                    "equipPlanCreateTime", "2026-11-01 10:00:00");
            return new PlanPage(List.of(plan), pageNo < 1 ? 1 : pageNo,
                    pageSize < 1 ? 10 : pageSize, 1L, 1);
        }

        @Override
        public TaskPage selectEquipTasks(String equipMan, Integer planMonth,
                                         String taskStatus, Integer isSend, int pageNo, int pageSize) {
            return new TaskPage(List.of(equipTaskRow()), pageNo < 1 ? 1 : pageNo,
                    pageSize < 1 ? 10 : pageSize, 1L, 1);
        }

        @Override
        public PlanTasks selectEquipPlanTasks(String equipPlanId) {
            return new PlanTasks(equipPlanId, List.of(equipTaskRow()));
        }

        private Map<String, Object> equipTaskRow() {
            return row("equipTaskId", "task-1", "equipPlanId", "plan-1", "code", null,
                    "planMan", "张三", "equipMan", "李四", "equipManAccount", "lisi",
                    "planMonth", 11, "planBeginTimeString", "2026-11-01",
                    "planEndTimeString", "2026-11-30", "equipContent", "管网",
                    "equipCount", "10", "equipArea", "城市", "equipLine", "1号线",
                    "mapScope", null, "planDealCondition", "已执行",
                    "isSend", 0, "taskStatus", "未执行",
                    "finishRatie", null, "notFinishRatie", null,
                    "undoneReason", null, "createTime", "2026-11-01 10:00:00",
                    "allotTime", null, "finishTime", null, "flowTaskId", "task-flow-1");
        }

        @Override
        public List<Map<String, Object>> selectEquipGroups() {
            return list(row("groupId", "g1", "groupName", "闸门班"));
        }

        @Override
        public ReportPage selectEquipReport(String deptId, String userId, String planMonth,
                                             int pageNo, int pageSize) {
            Map<String, Object> row = row("userId", "u1", "userName", "zhangsan", "realName", "张三",
                    "mobile", "13800000000", "planMonth", "9", "totalTasks", 10, "finishedTasks", 8);
            Map<String, Object> summary = row("total", 20, "finished", 15, "unfinished", 5);
            row.put("deptName", "闸门班");
            row.put("unfinishedTasks", 2);
            row.put("planFinishRate", 80);
            row.put("lineSummary", summary);
            row.put("lines", List.of(row("lineName", "1号线", "donePoints", 9, "undonePoints", 1)));
            return new ReportPage(List.of(row), pageNo < 1 ? 1 : pageNo,
                    pageSize < 1 ? 20 : pageSize, 1L, 1);
        }

        @Override
        public ReportPage selectEquipReportEvents(String userId, String planMonth,
                                                   int pageNo, int pageSize) {
            Map<String, Object> event = row("eventId", "ev-1",
                    "eventTime", "2026-11-01 08:00:00.0", "eventAddr", "石景山路 1 号",
                    "eventDes", "井盖异响", "reportTime", "2026-11-01 08:05:00.0",
                    "userId", "u1", "userName", "zhangsan",

                    "equipPlanId", null, "planLink", "unavailable");
            return new ReportPage(List.of(event), pageNo < 1 ? 1 : pageNo,
                    pageSize < 1 ? 20 : pageSize, 1L, 1);
        }

        @Override
        public List<Map<String, Object>> selectEquipReportExportRows(String deptId, String userId,
                                                                     String planMonth) {
            ReportPage page = selectEquipReport(deptId, userId, planMonth, 1, 200);
            return page.dataList();
        }
        };
    }
}
