package com.l3water.routing.query;

import java.util.Date;
import java.util.List;
import java.util.Map;

public interface RoutingQueryPort {

    Map<String, Object> selectRoutingPlanDetail(String routingPlanId);

    int updateRoutingPlanForm(String routingPlanId, Map<String, Object> form);

    List<Map<String, Object>> selectUsersByDeptId(String deptId);

    List<Map<String, Object>> selectUsersByGroupId(String groupId);

    List<Map<String, Object>> selectRoutingMans();

    List<String> selectUserGroupNames(String userId);

    boolean taskExists(String taskId);

    boolean allTasksExist(List<String> taskIds);

    List<Map<String, Object>> selectNewRoutingXys();

    List<Map<String, Object>> selectRoutingHistXys(String userName, String taskId,
                                                   String dateStart, String dateEnd);

    int insertRoutingXys(List<Map<String, Object>> xys);

    int signInRoutingPlan(String routingPlanId, String mapScope);

    int updateRoutingLineAndScope(String routingPlanId, String routingLine, String mapScope);

    int updateRoutingTaskProgress(String routingTaskId, String taskStatus,
                                  String finishRatie, String notFinishRatie, String undoneReason,
                                  String planBeginTime, String planEndTime);

    int updateRoutingTaskStartTime(String routingTaskId);

    int insertRoutingPlan(Map<String, Object> plan);

    int updateRoutingPlanFlow(String routingPlanId, Integer isSubmit, String dealCondition,
                              Integer generateTaskStatus, String processId);

    int deleteRoutingPlan(String routingPlanId);

    int updateRoutingPlanApproval(String routingPlanId, Integer isSubmit, String approveReason,
                                  Integer generateTaskStatus);

    int insertRoutingTask(String routingTaskId, String routingPlanId, int isSend,
                          String taskStatus, String executeTime);

    default int assignRoutingTask(String routingTaskId, String routingMan, String code,
                                  String taskStatus) {
        return assignRoutingTask(routingTaskId, routingMan, code, taskStatus, null);
    }

    int assignRoutingTask(String routingTaskId, String routingMan, String code,
                          String taskStatus, Date deadline);

    String selectAssignFlowTaskId(String routingPlanId);

    boolean isRoutingTaskAssigned(String routingTaskId);

    int updateRoutingTaskFinish(String routingTaskId, String finishRatie, String notFinishRatie);

    int updateRoutingPlanFinish(String routingPlanId);

    List<Map<String, Object>> selectTasksByPlan(String routingPlanId);

    String selectPlanIdByTaskId(String routingTaskId);

    Map<String, Object> selectMobileTaskDetail(String routingPlanId);

    List<Map<String, Object>> selectRoutingDayReport(String routingMan, String date);

    List<Map<String, Object>> selectRoutingMonthReport(String routingMan, String month);

    List<Map<String, Object>> selectRoutingDayEvents(String routingMan, String date);

    List<Map<String, Object>> selectRoutingMonthEvents(String routingMan, String month);

    HisTrackPage selectHisTrack(String dateStart, String dateEnd, String deptId, String routingMan,
                                int pageNo, int pageSize);

    record HisTrackPage(List<Map<String, Object>> dataList, int pageNo, int pageSize, long total, int pages) {
    }

    PlanPage selectRoutingPlans(String planMonth, String deptId, String routingMan, String routingType,
                                String status, String keyword, String participantUserId,
                                int pageNo, int pageSize);

    PlanTimeline selectRoutingPlanTimeline(String routingPlanId);

    record PlanPage(List<Map<String, Object>> dataList, int pageNo, int pageSize, long total, int pages,
                    Map<String, Object> summary) {
    }

    record PlanTimeline(String routingPlanId, String processId, List<Map<String, Object>> nodes) {
    }

    List<Map<String, Object>> selectRoutingTasksByPlan(String routingPlanId);

    TaskPage selectRoutingTasks(String status, String routingMan, String dateStart, String dateEnd,
                                String routingPlanId, String keyword, String participantUserId,
                                int pageNo, int pageSize);

    record TaskPage(List<Map<String, Object>> dataList, int pageNo, int pageSize, long total, int pages,
                    Map<String, Object> summary) {
    }

    int insertCompensation(CompensationRecord rec);

    String resolveProcessInstanceId(String taskId);

    record CompensationRecord(String id, String operationId, String operation,
                              String routingPlanId, String routingTaskId,
                              String flowTaskId, String procInstId, String flowVars,
                              String status, String reason, String operator) {
    }
}
