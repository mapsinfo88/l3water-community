package com.l3water.act;

import java.sql.Timestamp;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;

public class ActRuntimeStore {

    private final JdbcTemplate jdbc;

    public ActRuntimeStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> taskRow(String taskId) {
        return jdbc.queryForMap("select ID_, EXECUTION_ID_, PROC_INST_ID_, PROC_DEF_ID_,"
                + " TASK_DEF_KEY_, NAME_, ASSIGNEE_ from act_ru_task where ID_ = ?", taskId);
    }

    public boolean taskExists(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return false;
        }
        Integer n = jdbc.queryForObject("select count(*) from act_ru_task where ID_ = ?",
                Integer.class, taskId);
        return n != null && n > 0;
    }

    public void assignTask(String taskId, String userId) {
        jdbc.update("update act_ru_task set ASSIGNEE_ = ? where ID_ = ?", userId, taskId);
    }

    public void claimTaskHistory(String taskId, String userId, Timestamp time) {
        jdbc.update("update act_hi_taskinst set ASSIGNEE_ = ?, CLAIM_TIME_ = ? where ID_ = ?",
                userId, time, taskId);
    }

    public void closeTaskHistory(String taskId, Timestamp end, Long durationMs) {
        jdbc.update("update act_hi_taskinst set END_TIME_ = ?, DURATION_ = ? where ID_ = ?",
                end, durationMs, taskId);
    }

    public void deleteTask(String taskId) {
        jdbc.update("delete from act_ru_task where ID_ = ?", taskId);
    }

    public void deleteTasksOf(String processInstanceId) {
        jdbc.update("delete from act_ru_task where PROC_INST_ID_ = ?", processInstanceId);
    }

    public void deleteCandidateLinks(String taskId) {
        jdbc.update("delete from act_ru_identitylink where TASK_ID_ = ?", taskId);
    }

    public void deleteLinksOf(String processInstanceId) {
        jdbc.update("delete from act_ru_identitylink where PROC_INST_ID_ = ?", processInstanceId);
    }

    public void closeActivity(String executionId, String actId, Timestamp end, Long durationMs) {
        jdbc.update("update act_hi_actinst set END_TIME_ = ?, DURATION_ = ?"
                + " where EXECUTION_ID_ = ? and ACT_ID_ = ? and END_TIME_ is null",
                end, durationMs, executionId, actId);
    }

    public void closeAllActivities(String processInstanceId, Timestamp end) {
        jdbc.update("update act_hi_actinst set END_TIME_ = ?"
                + " where PROC_INST_ID_ = ? and END_TIME_ is null", end, processInstanceId);
    }

    public void closeInstance(String processInstanceId, Timestamp end, String reason) {
        jdbc.update("update act_hi_procinst set END_TIME_ = ?, DELETE_REASON_ = ?"
                + " where PROC_INST_ID_ = ? and END_TIME_ is null", end, reason, processInstanceId);
    }

    public void closeAllTaskHistory(String processInstanceId, Timestamp end, String reason) {
        jdbc.update("update act_hi_taskinst set END_TIME_ = ?, DELETE_REASON_ = ?"
                + " where PROC_INST_ID_ = ? and END_TIME_ is null", end, reason, processInstanceId);
    }

    public void deleteVariablesOf(String processInstanceId) {
        jdbc.update("delete from act_ru_variable where PROC_INST_ID_ = ?", processInstanceId);
    }

    public void deleteExecutionsOf(String processInstanceId) {
        jdbc.update("delete from act_ru_execution where PROC_INST_ID_ = ?", processInstanceId);
    }

    public Map<String, Object> executionRoot(String executionId) {
        return jdbc.queryForMap(
                "select BUSINESS_KEY_, PROC_DEF_ID_ from act_ru_execution where ID_ = ?", executionId);
    }

    public void insertChildExecution(String id, String processInstanceId, String businessKey,
                                     String parentId, String procDefId, String actId) {
        jdbc.update("insert into act_ru_execution (ID_, REV_, PROC_INST_ID_, BUSINESS_KEY_, PARENT_ID_,"
                + " PROC_DEF_ID_, ACT_ID_, IS_ACTIVE_, IS_CONCURRENT_, IS_SCOPE_, IS_EVENT_SCOPE_,"
                + " SUSPENSION_STATE_) values (?,1,?,?,?,?,?,1,1,0,0,1)",
                id, processInstanceId, businessKey, parentId, procDefId, actId);
    }

    public void markConcurrentAt(String executionId, String gatewayId) {
        jdbc.update("update act_ru_execution set IS_CONCURRENT_ = 1, ACT_ID_ = ? where ID_ = ?",
                gatewayId, executionId);
    }

    public void parkAt(String executionId, String gatewayId) {
        jdbc.update("update act_ru_execution set ACT_ID_ = ?, IS_ACTIVE_ = 0 where ID_ = ?",
                gatewayId, executionId);
    }

    public java.util.List<Map<String, Object>> executionsOf(String processInstanceId) {
        return jdbc.queryForList(
                "select ID_, ACT_ID_, IS_ACTIVE_, PARENT_ID_ from act_ru_execution where PROC_INST_ID_ = ?",
                processInstanceId);
    }

    public void deleteExecution(String executionId) {
        jdbc.update("delete from act_ru_execution where ID_ = ?", executionId);
    }

    public void reviveAt(String executionId, String gatewayId) {
        jdbc.update("update act_ru_execution set IS_ACTIVE_ = 1, IS_CONCURRENT_ = 0, PARENT_ID_ = null,"
                + " ACT_ID_ = ? where ID_ = ?", gatewayId, executionId);
    }

    public void moveTo(String executionId, String actId) {
        jdbc.update("update act_ru_execution set ACT_ID_ = ? where ID_ = ?", actId, executionId);
    }

    public java.util.List<Map<String, Object>> queryRuntimeTasks(String assignee, java.util.List<String> groups,
                                                                 String processInstanceId, String businessKey,
                                                                 java.util.List<String> procDefIds) {
        StringBuilder sql = new StringBuilder("select t.ID_ taskId, t.NAME_ taskName, t.TASK_DEF_KEY_ taskDefKey,"
                + " t.ASSIGNEE_ assignee, t.PROC_INST_ID_ procInstId, t.PROC_DEF_ID_ procDefId,"
                + " t.CREATE_TIME_ createTime, e.BUSINESS_KEY_ businessKey"
                + " from act_ru_task t left join act_ru_execution e on e.ID_ = t.EXECUTION_ID_"
                + " where 1=1");
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (assignee != null && !assignee.isBlank()) {

            sql.append(" and (t.ASSIGNEE_ = ?");
            args.add(assignee);
            if (groups != null && !groups.isEmpty()) {
                sql.append(" or exists (select 1 from act_ru_identitylink il where il.TASK_ID_ = t.ID_"
                        + " and il.TYPE_ = 'candidate' and il.GROUP_ID_ in (")
                        .append(placeholders(groups.size())).append("))");
                args.addAll(groups);
            }
            sql.append(" or (t.ASSIGNEE_ is null and not exists (select 1 from act_ru_identitylink il2"
                    + " where il2.TASK_ID_ = t.ID_ and il2.TYPE_ = 'candidate'))");
            sql.append(")");
        }
        if (processInstanceId != null && !processInstanceId.isBlank()) {
            sql.append(" and t.PROC_INST_ID_ = ?");
            args.add(processInstanceId);
        }
        if (businessKey != null && !businessKey.isBlank()) {
            sql.append(" and e.BUSINESS_KEY_ = ?");
            args.add(businessKey);
        }
        if (procDefIds != null) {

            if (procDefIds.isEmpty()) {
                sql.append(" and 1 = 0");
            } else {
                sql.append(" and t.PROC_DEF_ID_ in (").append(placeholders(procDefIds.size())).append(')');
                args.addAll(procDefIds);
            }
        }
        sql.append(" order by t.CREATE_TIME_ desc");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    private static String placeholders(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('?');
        }
        return sb.toString();
    }

    public boolean instanceRunning(String processInstanceId) {
        Integer n = jdbc.queryForObject("select count(*) from act_hi_procinst"
                + " where PROC_INST_ID_ = ? and END_TIME_ is null", Integer.class, processInstanceId);
        return n != null && n > 0;
    }

    public void insertInstanceHistory(String procInstId, String businessKey, String procDefId,
                                      Timestamp start, String startUserId, String startActId,
                                      String name) {
        jdbc.update("insert into act_hi_procinst (ID_, PROC_INST_ID_, BUSINESS_KEY_, PROC_DEF_ID_,"
                + " START_TIME_, START_USER_ID_, START_ACT_ID_, NAME_) values (?,?,?,?,?,?,?,?)",
                procInstId, procInstId, businessKey, procDefId, start, startUserId, startActId, name);
    }

    public void insertRootExecution(String procInstId, String businessKey, String procDefId,
                                    String startActId) {
        jdbc.update("insert into act_ru_execution (ID_, REV_, PROC_INST_ID_, BUSINESS_KEY_, PROC_DEF_ID_,"
                + " ACT_ID_, IS_ACTIVE_, IS_CONCURRENT_, IS_SCOPE_, IS_EVENT_SCOPE_, SUSPENSION_STATE_)"
                + " values (?,1,?,?,?,?,1,0,0,0,1)",
                procInstId, procInstId, businessKey, procDefId, startActId);
    }

    public boolean hasOpenActivity(String executionId, String actId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from act_hi_actinst where EXECUTION_ID_ = ? and ACT_ID_ = ? and END_TIME_ is null",
                Integer.class, executionId, actId);
        return n != null && n > 0;
    }

    public void insertActivity(String procDefId, String procInstId, String executionId,
                               String actId, String actName, String actType, Timestamp start) {
        jdbc.update("insert into act_hi_actinst (ID_, PROC_DEF_ID_, PROC_INST_ID_, EXECUTION_ID_, ACT_ID_,"
                + " ACT_NAME_, ACT_TYPE_, START_TIME_) values (?,?,?,?,?,?,?,?)",
                java.util.UUID.randomUUID().toString(), procDefId, procInstId, executionId, actId,
                actName, actType, start);
    }

    public void insertTask(String taskId, String executionId, String procInstId, String procDefId,
                           String name, String parentTaskId, String taskDefKey, String assignee,
                           Timestamp createTime) {
        jdbc.update("insert into act_ru_task (ID_, REV_, EXECUTION_ID_, PROC_INST_ID_, PROC_DEF_ID_, NAME_,"
                + " PARENT_TASK_ID_, TASK_DEF_KEY_, ASSIGNEE_, PRIORITY_, CREATE_TIME_, SUSPENSION_STATE_)"
                + " values (?,1,?,?,?,?,?,?,?,50,?,1)",
                taskId, executionId, procInstId, procDefId, name, parentTaskId, taskDefKey, assignee,
                createTime);
    }

    public void insertTaskHistory(String taskId, String procDefId, String taskDefKey, String procInstId,
                                  String executionId, String name, String parentTaskId,
                                  String assignee, Timestamp start) {
        jdbc.update("insert into act_hi_taskinst (ID_, PROC_DEF_ID_, TASK_DEF_KEY_, PROC_INST_ID_, EXECUTION_ID_,"
                + " NAME_, PARENT_TASK_ID_, ASSIGNEE_, PRIORITY_, START_TIME_) values (?,?,?,?,?,?,?,?,50,?)",
                taskId, procDefId, taskDefKey, procInstId, executionId, name, parentTaskId, assignee, start);
    }

    public void insertCandidateGroup(String taskId, String procInstId, String procDefId, String groupId) {
        jdbc.update("insert into act_ru_identitylink (ID_, REV_, GROUP_ID_, TYPE_, TASK_ID_, PROC_INST_ID_,"
                + " PROC_DEF_ID_) values (?,1,?, 'candidate', ?,?,?)",
                java.util.UUID.randomUUID().toString(), groupId, taskId, procInstId, procDefId);
    }

    public void insertCandidateGroupHistory(String taskId, String procInstId, String groupId) {
        jdbc.update("insert into act_hi_identitylink (ID_, GROUP_ID_, TYPE_, TASK_ID_, PROC_INST_ID_)"
                + " values (?,?, 'candidate', ?,?)",
                java.util.UUID.randomUUID().toString(), groupId, taskId, procInstId);
    }

    public Map<String, Object> taskForSign(String taskId) {
        return jdbc.queryForMap(
                "select ID_ taskId, EXECUTION_ID_ execId, PROC_INST_ID_ pid, PROC_DEF_ID_ procDefId,"
                        + " TASK_DEF_KEY_ nodeId, ASSIGNEE_ assignee, CREATE_TIME_ createTime"
                        + " from act_ru_task where ID_ = ?", taskId);
    }

    public void upsertVariable(String executionId, String processInstanceId, String name, String textValue) {
        jdbc.update("delete from act_ru_variable where PROC_INST_ID_ = ? and NAME_ = ?",
                processInstanceId, name);
        jdbc.update("insert into act_ru_variable (ID_, REV_, TYPE_, NAME_, EXECUTION_ID_, PROC_INST_ID_, TEXT_)"
                + " values (?,1,'string',?,?,?,?)",
                java.util.UUID.randomUUID().toString(), name, executionId, processInstanceId, textValue);
    }

    public java.util.List<Map<String, Object>> variablesOf(String processInstanceId) {
        return jdbc.queryForList(
                "select NAME_, TEXT_, LONG_, DOUBLE_ from act_ru_variable where PROC_INST_ID_ = ?",
                processInstanceId);
    }

    public void skipTask(String taskId, Timestamp end, String reason) {
        jdbc.update("update act_hi_taskinst set END_TIME_ = ?, DELETE_REASON_ = ?"
                + " where ID_ = ? and END_TIME_ is null", end, reason, taskId);
        jdbc.update("delete from act_ru_task where ID_ = ?", taskId);
        jdbc.update("delete from act_ru_identitylink where TASK_ID_ = ?", taskId);
    }

    public void insertEndActivity(String procDefId, String procInstId, String executionId,
                                  String actId, String actName, Timestamp end) {
        jdbc.update("insert into act_hi_actinst (ID_, PROC_DEF_ID_, PROC_INST_ID_, EXECUTION_ID_, ACT_ID_,"
                + " ACT_NAME_, ACT_TYPE_, START_TIME_, END_TIME_) values (?,?,?,?,?,?,?,?,?)",
                java.util.UUID.randomUUID().toString(), procDefId, procInstId, executionId, actId,
                actName, "endEvent", end, end);
    }

    public int remainingExecutions(String processInstanceId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from act_ru_execution where PROC_INST_ID_ = ?",
                Integer.class, processInstanceId);
        return n == null ? 0 : n;
    }

    public void finishInstance(String processInstanceId, String endActId, Timestamp end, long durationMs) {
        jdbc.update("update act_hi_procinst set END_TIME_ = ?, END_ACT_ID_ = ?, DURATION_ = ?"
                + " where PROC_INST_ID_ = ?", end, endActId, durationMs, processInstanceId);
    }

    public int countFinishedInstances(String processInstanceId) {
        Integer n = jdbc.queryForObject("select count(*) from act_hi_procinst"
                + " where PROC_INST_ID_ = ? and END_TIME_ is not null", Integer.class, processInstanceId);
        return n == null ? 0 : n;
    }

    public Integer taskSuspensionState(String taskId) {
        return jdbc.query("select SUSPENSION_STATE_ from act_ru_task where ID_ = ?",
                rs -> rs.next() ? rs.getInt(1) : null, taskId);
    }

    public String instanceStarter(String processInstanceId) {
        return jdbc.query("select START_USER_ID_ from act_hi_procinst where PROC_INST_ID_ = ?",
                rs -> rs.next() ? rs.getString(1) : null, processInstanceId);
    }

    public Timestamp taskStartTime(String taskId) {
        return jdbc.query("select START_TIME_ from act_hi_taskinst where ID_ = ?",
                rs -> rs.next() ? rs.getTimestamp(1) : null, taskId);
    }

    public int countChildExecutions(String executionId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from act_ru_execution where PARENT_ID_ = ?", Integer.class, executionId);
        return n == null ? 0 : n;
    }

    public int countParentLinked(String executionId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from act_ru_execution where ID_ = ? and PARENT_ID_ is not null",
                Integer.class, executionId);
        return n == null ? 0 : n;
    }

    public Map<String, Object> signerSourceFromRuntime(String taskId) {
        return jdbc.queryForMap("select ID_ taskId, ASSIGNEE_ assignee, TASK_DEF_KEY_ actId,"
                + " CREATE_TIME_ createTime, PROC_INST_ID_ pid from act_ru_task where ID_ = ?", taskId);
    }

    public java.util.List<Map<String, Object>> signerSourceFromHistory(String taskId) {
        return jdbc.queryForList(
                "select ID_ taskId, ASSIGNEE_ assignee, TASK_DEF_KEY_ actId, START_TIME_ createTime,"
                        + " END_TIME_ endTime, PROC_INST_ID_ pid from act_hi_taskinst where ID_ = ?", taskId);
    }

    public java.util.List<Map<String, Object>> signerTaskRows(String taskId) {
        return jdbc.queryForList(
                "select ID_ taskId, EXECUTION_ID_ execId, PROC_INST_ID_ pid, PROC_DEF_ID_ procDefId,"
                        + " TASK_DEF_KEY_ nodeId, ASSIGNEE_ assignee, CREATE_TIME_ createTime"
                        + " from act_ru_task where ID_ = ?", taskId);
    }

    public Map<String, Object> signTargetOf(String signGroup) {
        return jdbc.queryForMap(
                "select PROC_DEF_ID procDefId, ACT_ID actId from bpm_task_sign where SIGN_GROUP = ? limit 1",
                signGroup);
    }

    public java.util.List<Map<String, Object>> currentActIds(String processInstanceId) {
        return jdbc.queryForList(
                "select ACT_ID_ actId from act_ru_execution where PROC_INST_ID_ = ?", processInstanceId);
    }

    public java.util.List<Map<String, Object>> taskHistoryOf(String processInstanceId) {
        return jdbc.queryForList(
                "select ID_ taskId, NAME_ taskName, TASK_DEF_KEY_ taskDefKey, ASSIGNEE_ assignee,"
                        + " DATE_FORMAT(START_TIME_,'%Y-%m-%d %H:%i:%s') startTime,"
                        + " DATE_FORMAT(END_TIME_,'%Y-%m-%d %H:%i:%s') endTime,"
                        + " DURATION_ duration, DELETE_REASON_ deleteReason"
                        + " from act_hi_taskinst where PROC_INST_ID_ = ? order by START_TIME_ asc",
                processInstanceId);
    }

    public java.util.List<Map<String, Object>> activityHistoryOf(String processInstanceId) {
        return jdbc.queryForList(
                "select ACT_ID_ actId, ACT_NAME_ actName, ACT_TYPE_ actType,"
                        + " DATE_FORMAT(START_TIME_,'%Y-%m-%d %H:%i:%s') startTime,"
                        + " DATE_FORMAT(END_TIME_,'%Y-%m-%d %H:%i:%s') endTime"
                        + " from act_hi_actinst where PROC_INST_ID_ = ? order by START_TIME_ asc, ACT_ID_ asc",
                processInstanceId);
    }

    public java.util.List<Map<String, Object>> variablesSnapshot(String processInstanceId) {
        return jdbc.queryForList(
                "select NAME_ name, TEXT_ value, TYPE_ type from act_ru_variable"
                        + " where PROC_INST_ID_ = ? order by NAME_ asc", processInstanceId);
    }

    public void setSuspended(String processInstanceId, boolean suspended) {
        int state = suspended ? 2 : 1;
        jdbc.update("update act_ru_execution set SUSPENSION_STATE_ = ? where PROC_INST_ID_ = ?",
                state, processInstanceId);
        jdbc.update("update act_ru_task set SUSPENSION_STATE_ = ? where PROC_INST_ID_ = ?",
                state, processInstanceId);
    }

    public boolean isSuspended(String processInstanceId) {
        Integer state = jdbc.query(
                "select SUSPENSION_STATE_ from act_ru_execution where PROC_INST_ID_ = ?",
                rs -> rs.next() ? rs.getInt(1) : null, processInstanceId);
        return state != null && state == 2;
    }

    public java.util.List<Map<String, Object>> instanceSummary(String processInstanceId) {        return jdbc.queryForList(
                "select PROC_INST_ID_ processInstanceId, BUSINESS_KEY_ businessKey, PROC_DEF_ID_ procDefId,"
                        + " NAME_ processName, START_USER_ID_ startUserId, DELETE_REASON_ deleteReason,"
                        + " DATE_FORMAT(START_TIME_,'%Y-%m-%d %H:%i:%s') startTime,"
                        + " DATE_FORMAT(END_TIME_,'%Y-%m-%d %H:%i:%s') endTime"
                        + " from act_hi_procinst where PROC_INST_ID_ = ?", processInstanceId);
    }

    public int runningTasksOfDefinition(String defId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from act_ru_task t join bpm_definition_version v"
                        + " on v.ACTDEFID = t.PROC_DEF_ID_ where v.DEFID = ?",
                Integer.class, defId);
        return n == null ? 0 : n;
    }

    public int runningTasksOfProcDef(String actDefId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from act_ru_task where PROC_DEF_ID_ = ?", Integer.class, actDefId);
        return n == null ? 0 : n;
    }

    public int historyInstancesOfProcDef(String actDefId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from act_hi_procinst where PROC_DEF_ID_ = ?", Integer.class, actDefId);
        return n == null ? 0 : n;
    }

    public void transferTask(String taskId, String toUserId) {
        jdbc.update("update act_ru_task set ASSIGNEE_ = ? where ID_ = ?", toUserId, taskId);
        jdbc.update("update act_hi_taskinst set ASSIGNEE_ = ? where ID_ = ?", toUserId, taskId);
    }

    public void insertComment(String taskId, String processInstanceId, String userId,
                              String action, String message) {
        jdbc.update("insert into act_hi_comment (ID_, TYPE_, TIME_, USER_ID_, TASK_ID_, PROC_INST_ID_,"
                        + " ACTION_, MESSAGE_) values (?, 'comment', now(), ?, ?, ?, ?, ?)",
                java.util.UUID.randomUUID().toString(), userId, taskId, processInstanceId, action, message);
    }

    public String taskAssignee(String taskId) {
        return jdbc.query("select ASSIGNEE_ from act_ru_task where ID_ = ?",
                rs -> rs.next() ? rs.getString(1) : null, taskId);
    }

    public String instanceDeleteReason(String processInstanceId) {
        return jdbc.query("select DELETE_REASON_ from act_hi_procinst where PROC_INST_ID_ = ?",
                rs -> rs.next() ? rs.getString(1) : null, processInstanceId);
    }
}
