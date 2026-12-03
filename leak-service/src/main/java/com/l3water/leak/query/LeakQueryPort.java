package com.l3water.leak.query;

import java.util.Date;
import java.util.List;
import java.util.Map;

public interface LeakQueryPort {

    List<Map<String, Object>> selectLeakPipeStates(String leaktime, String username);

    Map<String, Object> selectLeakPlanDetail(String leakPlanId);

    int updateLeakPlanForm(String leakPlanId, Map<String, Object> form);

    List<Map<String, Object>> selectUsersByDeptId(String deptId);

    List<Map<String, Object>> selectUsersByGroupId(String groupId);

    List<Map<String, Object>> selectLeakGroups();

    boolean taskExists(String taskId);

    boolean allTasksExist(List<String> taskIds);

    int updateLeakTaskProgress(String leakTaskId, String taskStatus,
                               String finishRatie, String notFinishRatie, String undoneReason);

    int finishLeakTask(String leakTaskId, String taskStatus);

    String taskStatusValue(String code);

    int insertLeakPlan(Map<String, Object> plan);

    int updateLeakPlanFlow(String leakPlanId, Integer isSubmit, String dealCondition,
                           Integer generateTaskStatus, String processId);

    int deleteLeakPlan(String leakPlanId);

    int updateLeakPlanApproval(String leakPlanId, Integer isSubmit, String approveReason);

    int insertLeakTask(String leakTaskId, String leakPlanId, int isSend, String taskStatus);

    default int assignLeakTask(String leakTaskId, String leakManId, String taskStatus) {
        return assignLeakTask(leakTaskId, leakManId, taskStatus, null);
    }

    int assignLeakTask(String leakTaskId, String leakManId, String taskStatus, Date deadline);

    ReportPage selectLeakReport(String deptId, String userId, String planMonth,
                                int pageNo, int pageSize);

    record ReportPage(List<Map<String, Object>> dataList, int pageNo, int pageSize, long total, int pages) {
    }

    PlanPage selectLeakPlans(String planMonth, String deptId, String userId, String status,
                             String keyword, String planMan, int pageNo, int pageSize);

    record PlanPage(List<Map<String, Object>> dataList, int pageNo, int pageSize, long total, int pages) {
    }

    PlanTimeline selectLeakPlanTimeline(String leakPlanId);

    record PlanTimeline(String leakPlanId, String processId, List<Map<String, Object>> nodes) {
    }

    PlanTasks selectLeakPlanTasks(String leakPlanId);

    record PlanTasks(String leakPlanId, List<Map<String, Object>> dataList) {
    }

    TaskPage selectLeakTasks(String leakMan, Integer planMonth, String taskStatus,
                             Integer isSend, int pageNo, int pageSize);

    record TaskPage(List<Map<String, Object>> dataList, int pageNo, int pageSize, long total, int pages) {
    }

    String resolveProcessInstanceId(String taskId);

    int insertCompensation(CompensationRecord rec);

    record CompensationRecord(String id, String operationId, String operation,
                              String leakPlanId, String leakTaskId, String flowTaskId,
                              String procInstId, String status, String reason,
                              String operator) {
    }

    ReportPage selectLeakReportEvents(String userId, String planMonth, int pageNo, int pageSize);

    List<Map<String, Object>> selectLeakReportExportRows(String deptId, String userId, String planMonth);
}
