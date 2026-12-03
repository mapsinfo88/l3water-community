package com.l3water.equip.query;

import java.util.Date;
import java.util.List;
import java.util.Map;

public interface EquipQueryPort {

    List<Map<String, Object>> selectEquipPipeStates(String equiptime, String username);

    Map<String, Object> selectEquipPlanDetail(String equipPlanId);

    int updateEquipPlanForm(String equipPlanId, Map<String, Object> form);

    List<Map<String, Object>> selectUsersByDeptId(String deptId);

    List<Map<String, Object>> selectUsersByGroupId(String groupId);

    boolean taskExists(String taskId);

    boolean allTasksExist(List<String> taskIds);

    int updateEquipTaskProgress(String equipTaskId, String taskStatus,
                               String finishRatie, String notFinishRatie, String undoneReason);

    int finishEquipTask(String equipTaskId, String taskStatus);

    String taskStatusValue(String code);

    int insertEquipPlan(Map<String, Object> plan);

    int updateEquipPlanFlow(String equipPlanId, Integer isSubmit, String dealCondition,
                            Integer generateTaskStatus, String processId);

    int deleteEquipPlan(String equipPlanId);

    int updateEquipPlanApproval(String equipPlanId, Integer isSubmit, String approveReason);

    int insertEquipTask(String equipTaskId, String equipPlanId, int isSend, String taskStatus);

    default int assignEquipTask(String equipTaskId, String equipManId, String taskStatus) {
        return assignEquipTask(equipTaskId, equipManId, taskStatus, null);
    }

    int assignEquipTask(String equipTaskId, String equipManId, String taskStatus, Date deadline);

    ReportPage selectEquipReport(String deptId, String userId, String planMonth,
                                 int pageNo, int pageSize);

    record ReportPage(List<Map<String, Object>> dataList, int pageNo, int pageSize, long total, int pages) {
    }

    PlanPage selectEquipPlans(String planMan, Integer planMonth,
                              List<Integer> isSubmit, int pageNo, int pageSize);

    TaskPage selectEquipTasks(String equipMan, Integer planMonth,
                              String taskStatus, Integer isSend, int pageNo, int pageSize);

    PlanTasks selectEquipPlanTasks(String equipPlanId);

    List<Map<String, Object>> selectEquipGroups();

    ReportPage selectEquipReportEvents(String userId, String planMonth, int pageNo, int pageSize);

    List<Map<String, Object>> selectEquipReportExportRows(String deptId, String userId, String planMonth);

    record PlanPage(List<Map<String, Object>> dataList, int pageNo, int pageSize, long total, int pages) {
    }

    record TaskPage(List<Map<String, Object>> dataList, int pageNo, int pageSize, long total, int pages) {
    }

    record PlanTasks(String equipPlanId, List<Map<String, Object>> dataList) {
    }
}
