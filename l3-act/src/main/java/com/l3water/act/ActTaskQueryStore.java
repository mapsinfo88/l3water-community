package com.l3water.act;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;

public class ActTaskQueryStore {

    private final JdbcTemplate jdbc;

    public ActTaskQueryStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<String> groupsOf(String userId) {
          return jdbc.query("with recursive g as ("
                          + " select GROUPID from sys_group_member where MEMBERTYPE = 'U' and MEMBERID = ?"
                          + " union"
                          + " select m.GROUPID from sys_group_member m join g on m.MEMBERID = g.GROUPID"
                          + " and m.MEMBERTYPE = 'G'"
                          + ") select GROUPID from g",
                  (rs, i) -> rs.getString(1), userId);
      }

    public String groupPlaceholders(String userId) {
          int n = groupsOf(userId).size();
          if (n == 0) {
              return "select '__none__'";
          }
          StringBuilder sb = new StringBuilder();
          for (int i = 0; i < n; i++) {
              if (i > 0) {
                  sb.append(',');
              }
              sb.append('?');
          }
          return sb.toString();
      }

    public Object[] todoArgs(String userId) {
          List<Object> args = new ArrayList<>();
          args.add(userId);
          args.add(userId);
          args.addAll(groupsOf(userId));
          return args.toArray();
      }

    public Object[] candidateArgs(String userId) {
          List<Object> args = new ArrayList<>();
          args.add(userId);
          args.addAll(groupsOf(userId));
          return args.toArray();
      }

    public static Object[] concatArgs(String first, List<String> rest) {
          List<Object> args = new ArrayList<>();
          args.add(first);
          args.addAll(rest);
          return args.toArray();
      }

    public List<Map<String, Object>> todo(String userId) {
          List<Map<String, Object>> rows = jdbc.queryForList(
                  "select t.ID_ taskId, t.NAME_ taskName, t.TASK_DEF_KEY_ taskDefKey, t.ASSIGNEE_ assignee,"
                          + " t.PROC_INST_ID_ processInstanceId, t.PROC_DEF_ID_ procDefId,"
                          + " p.NAME_ processName, p.BUSINESS_KEY_ businessKey,"
                          + " DATE_FORMAT(t.CREATE_TIME_,'%Y-%m-%d %H:%i:%s') createTime,"
                          + " timestampdiff(minute, t.CREATE_TIME_, now()) ageMinutes"
                          + " from act_ru_task t left join act_hi_procinst p on p.PROC_INST_ID_ = t.PROC_INST_ID_"
                          + " where (t.ASSIGNEE_ = ?"

                          + " or exists (select 1 from act_ru_identitylink il where il.TASK_ID_ = t.ID_"
                          + " and il.TYPE_ = 'candidate'"
                          + " and (il.USER_ID_ = ? or il.GROUP_ID_ in (" + groupPlaceholders(userId) + ")))"
                          + " or (t.ASSIGNEE_ is null and not exists (select 1 from act_ru_identitylink il2"
                          + " where il2.TASK_ID_ = t.ID_ and il2.TYPE_ = 'candidate')))"
                          + " order by t.CREATE_TIME_ desc",
                  todoArgs(userId));
        return rows;
    }

    public List<Map<String, Object>> candidate(String userId) {
          List<Map<String, Object>> rows = jdbc.queryForList(
                  "select t.ID_ taskId, t.NAME_ taskName, t.TASK_DEF_KEY_ taskDefKey, t.ASSIGNEE_ assignee,"
                          + " t.PROC_INST_ID_ processInstanceId, t.PROC_DEF_ID_ procDefId,"
                          + " p.NAME_ processName, p.BUSINESS_KEY_ businessKey,"
                          + " DATE_FORMAT(t.CREATE_TIME_,'%Y-%m-%d %H:%i:%s') createTime,"
                          + " timestampdiff(minute, t.CREATE_TIME_, now()) ageMinutes"
                          + " from act_ru_task t left join act_hi_procinst p on p.PROC_INST_ID_ = t.PROC_INST_ID_"
                          + " where t.ASSIGNEE_ is null"
                          + " and exists (select 1 from act_ru_identitylink il where il.TASK_ID_ = t.ID_"
                          + " and il.TYPE_ = 'candidate'"
                          + " and (il.USER_ID_ = ? or il.GROUP_ID_ in (" + groupPlaceholders(userId) + ")))"
                          + " order by t.CREATE_TIME_ desc",
                  candidateArgs(userId));
        return rows;
    }

    public List<Map<String, Object>> done(String userId) {
          return jdbc.queryForList(
                  "select h.ID_ taskId, h.NAME_ taskName, h.TASK_DEF_KEY_ taskDefKey, h.ASSIGNEE_ assignee,"
                          + " h.PROC_INST_ID_ processInstanceId, p.NAME_ processName, p.BUSINESS_KEY_ businessKey,"
                          + " DATE_FORMAT(h.START_TIME_,'%Y-%m-%d %H:%i:%s') createTime,"
                          + " DATE_FORMAT(h.END_TIME_,'%Y-%m-%d %H:%i:%s') endTime"
                          + " from act_hi_taskinst h left join act_hi_procinst p on p.PROC_INST_ID_ = h.PROC_INST_ID_"
                          + " where h.ASSIGNEE_ = ? and h.END_TIME_ is not null"
                          + " order by h.END_TIME_ desc limit 200", userId);
      }

    public List<Map<String, Object>> started(String userId) {
          return jdbc.queryForList(
                  "select p.PROC_INST_ID_ processInstanceId, p.NAME_ processName, p.BUSINESS_KEY_ businessKey,"
                          + " DATE_FORMAT(p.START_TIME_,'%Y-%m-%d %H:%i:%s') createTime,"
                          + " DATE_FORMAT(p.END_TIME_,'%Y-%m-%d %H:%i:%s') endTime"
                          + " from act_hi_procinst p where p.START_USER_ID_ = ?"
                          + " order by p.START_TIME_ desc limit 200", userId);
      }

    public List<Map<String, Object>> involved(String userId) {
          return jdbc.queryForList(
                  "select p.PROC_INST_ID_ processInstanceId, p.NAME_ processName, p.BUSINESS_KEY_ businessKey,"
                          + " DATE_FORMAT(p.START_TIME_,'%Y-%m-%d %H:%i:%s') createTime,"
                          + " DATE_FORMAT(p.END_TIME_,'%Y-%m-%d %H:%i:%s') endTime"
                          + " from act_hi_procinst p where p.PROC_INST_ID_ in"
                          + " (select h.PROC_INST_ID_ from act_hi_taskinst h where h.ASSIGNEE_ = ?)"
                          + " order by p.START_TIME_ desc limit 200", userId);
      }

    public List<Map<String, Object>> candidates(String taskId) {
          return jdbc.queryForList(
                  "select il.GROUP_ID_ groupId, g.GROUPNAME groupName from act_ru_identitylink il"
                          + " left join sys_group g on g.ID = il.GROUP_ID_"
                          + " where il.TASK_ID_ = ? and il.TYPE_ = 'candidate'", taskId);
      }

    public List<Map<String, Object>> comments(String taskId) {
          return jdbc.queryForList(
                  "select USER_ID_ userId, ACTION_ action, MESSAGE_ message,"
                          + " DATE_FORMAT(TIME_,'%Y-%m-%d %H:%i:%s') time"
                          + " from act_hi_comment where TASK_ID_ = ? order by TIME_ asc", taskId);
      }

    public List<Map<String, Object>> agentTasksToMe(String userId, String agentActive) {
        return jdbc.queryForList(
                "select t.ID_ taskId, t.NAME_ taskName, t.TASK_DEF_KEY_ taskDefKey,"
                        + " t.ASSIGNEE_ assignee, u.REALNAME originalUserName,"
                        + " t.PROC_INST_ID_ processInstanceId, p.NAME_ processName,"
                        + " p.BUSINESS_KEY_ businessKey,"
                        + " DATE_FORMAT(t.CREATE_TIME_,'%Y-%m-%d %H:%i:%s') createTime"
                        + " from act_ru_task t"
                        + " left join sys_user u on u.ID = t.ASSIGNEE_"
                        + " left join act_hi_procinst p on p.PROC_INST_ID_ = t.PROC_INST_ID_"
                        + " where t.ASSIGNEE_ is not null and t.ASSIGNEE_ <> ?"
                        + " and exists (select 1 from sys_user_agent a where a.USERID = t.ASSIGNEE_ and"
                        + agentActive
                        + " and concat(',', replace(a.AGENTUSERIDS,' ',''), ',') like concat('%,', ?, ',%')"
                        + " and (a.ISGLOBAL = '1' or exists (select 1 from sys_user_agent_version av"
                        + " join bpm_definition_version v on v.VERSIONID = av.VERSIONID"
                        + " where av.AGENTID = a.AGENTID and v.ACTDEFID = t.PROC_DEF_ID_)))"
                        + " order by t.CREATE_TIME_ desc",
                userId, userId);
    }

    public List<Map<String, Object>> agentTasksFromMe(String userId, String agentActive) {
        return jdbc.queryForList(
                "select t.ID_ taskId, t.NAME_ taskName, t.TASK_DEF_KEY_ taskDefKey,"
                        + " t.ASSIGNEE_ assignee, t.PROC_INST_ID_ processInstanceId,"
                        + " t.PROC_DEF_ID_ procDefId, p.NAME_ processName, p.BUSINESS_KEY_ businessKey,"
                        + " DATE_FORMAT(t.CREATE_TIME_,'%Y-%m-%d %H:%i:%s') createTime"
                        + " from act_ru_task t"
                        + " left join act_hi_procinst p on p.PROC_INST_ID_ = t.PROC_INST_ID_"
                        + " where t.ASSIGNEE_ = ?"
                        + " and exists (select 1 from sys_user_agent a where a.USERID = t.ASSIGNEE_ and"
                        + agentActive
                        + " and coalesce(replace(a.AGENTUSERIDS,' ',''),'') <> ''"
                        + " and (a.ISGLOBAL = '1' or exists (select 1 from sys_user_agent_version av"
                        + " join bpm_definition_version v on v.VERSIONID = av.VERSIONID"
                        + " where av.AGENTID = a.AGENTID and v.ACTDEFID = t.PROC_DEF_ID_)))"
                        + " order by t.CREATE_TIME_ desc",
                userId);
    }

    public List<Map<String, Object>> agentLogs(String userId, boolean fromMe) {
        String where = fromMe ? " where l.ORIGINALUSERID = ?" : " where l.AGENTUSERID = ?";
        return jdbc.queryForList(
                "select l.ID id, l.TASKID taskId, h.NAME_ taskName, l.ACTPROCESSID processInstanceId,"
                        + " p.NAME_ processName, l.ORIGINALUSERID originalUserId,"
                        + " uo.REALNAME originalUserName, l.AGENTUSERID agentUserId,"
                        + " ua.REALNAME agentUserName, l.AGENTTYPE agentType,"
                        + " l.AGENTALLOCATIONTIME agentAllocationTime"
                        + " from bpm_task_agentlog l"
                        + " left join act_hi_taskinst h on h.ID_ = l.TASKID"
                        + " left join act_hi_procinst p on p.PROC_INST_ID_ = l.ACTPROCESSID"
                        + " left join sys_user uo on uo.ID = l.ORIGINALUSERID"
                        + " left join sys_user ua on ua.ID = l.AGENTUSERID"
                        + where + " order by l.AGENTALLOCATIONTIME desc",
                userId);
    }

    public List<Map<String, Object>> taskDetailRow(String taskId) {
        return jdbc.queryForList(
                "select t.ID_ taskId, t.NAME_ taskName, t.TASK_DEF_KEY_ taskDefKey, t.ASSIGNEE_ assignee,"
                        + " t.PROC_INST_ID_ processInstanceId, t.PROC_DEF_ID_ procDefId,"
                        + " DATE_FORMAT(t.CREATE_TIME_,'%Y-%m-%d %H:%i:%s') createTime,"
                        + " timestampdiff(minute, t.CREATE_TIME_, now()) ageMinutes,"
                        + " p.NAME_ processName, p.BUSINESS_KEY_ businessKey, p.START_USER_ID_ startUserId,"
                        + " DATE_FORMAT(p.START_TIME_,'%Y-%m-%d %H:%i:%s') startTime,"
                        + " (select v.VERSIONID from bpm_definition_version v where v.ACTDEFID = t.PROC_DEF_ID_ limit 1) versionId"
                        + " from act_ru_task t left join act_hi_procinst p on p.PROC_INST_ID_ = t.PROC_INST_ID_"
                        + " where t.ID_ = ?", taskId);
    }

    public List<Map<String, Object>> taskOrigin(String taskId) {
        return jdbc.queryForList(
                "select ASSIGNEE_ assignee, PROC_DEF_ID_ procDefId, PROC_INST_ID_ processInstanceId"
                        + " from act_ru_task where ID_ = ?", taskId);
    }

    public String taskProcessInstanceId(String taskId) {
        return jdbc.query("select PROC_INST_ID_ from act_ru_task where ID_ = ?",
                rs -> rs.next() ? rs.getString(1) : null, taskId);
    }

    public List<Map<String, Object>> remindRow(String taskId) {
        return jdbc.queryForList(
                "select t.NAME_ taskName, t.TASK_DEF_KEY_ taskDefKey, t.PROC_INST_ID_ processInstanceId,"
                        + " t.PROC_DEF_ID_ procDefId, timestampdiff(minute, t.CREATE_TIME_, now()) ageMinutes"
                        + " from act_ru_task t where t.ID_ = ?", taskId);
    }

    public List<Map<String, Object>> taskAssigneeAndDef(String taskId) {
        return jdbc.queryForList(
                "select ASSIGNEE_ assignee, PROC_DEF_ID_ procDefId from act_ru_task where ID_ = ?",
                taskId);
    }

    public int candidateCountByUser(String taskId, String userId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from act_ru_identitylink il"
                        + " where il.TASK_ID_ = ? and il.TYPE_ = 'candidate' and il.USER_ID_ = ?",
                Integer.class, taskId, userId);
        return n == null ? 0 : n;
    }

    public int candidateCountByGroups(String taskId, List<String> groups) {
        if (groups == null || groups.isEmpty()) {
            return 0;
        }
        String in = String.join(",", java.util.Collections.nCopies(groups.size(), "?"));
        Integer n = jdbc.queryForObject(
                "select count(*) from act_ru_identitylink il where il.TASK_ID_ = ? and il.TYPE_ = 'candidate'"
                        + " and il.GROUP_ID_ in (" + in + ")",
                Integer.class, concatArgs(taskId, groups));
        return n == null ? 0 : n;
    }

    public long countInstances(String whereSql, Object[] args) {
        Long n = jdbc.queryForObject("select count(*) from act_hi_procinst p" + whereSql, Long.class, args);
        return n == null ? 0L : n;
    }

    public List<Map<String, Object>> instancePage(String whereSql, Object[] pageArgs) {
        return jdbc.queryForList(
                "select p.PROC_INST_ID_ processInstanceId, p.BUSINESS_KEY_ businessKey,"
                        + " p.PROC_DEF_ID_ procDefId, p.NAME_ processName,"
                        + " DATE_FORMAT(p.START_TIME_,'%Y-%m-%d %H:%i:%s') startTime,"
                        + " DATE_FORMAT(p.END_TIME_,'%Y-%m-%d %H:%i:%s') endTime,"
                        + " p.DELETE_REASON_ deleteReason,"
                        + " p.START_USER_ID_ startUserId, p.START_ACT_ID_ startActId"
                        + " from act_hi_procinst p" + whereSql
                        + " order by p.START_TIME_ desc limit ? offset ?", pageArgs);
    }

    public List<Map<String, Object>> currentActsOfInstances(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        String in = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        return jdbc.queryForList(
                "select PROC_INST_ID_ procInstId, ACT_ID_ actId from act_ru_execution"
                        + " where PROC_INST_ID_ in (" + in + ")", ids.toArray());
    }

    public List<Map<String, Object>> tasksOfInstances(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        String in = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        return jdbc.queryForList(
                "select ID_ taskId, PROC_INST_ID_ procInstId, NAME_ taskName, TASK_DEF_KEY_ taskDefKey,"
                        + " ASSIGNEE_ assignee,"
                        + " DATE_FORMAT(CREATE_TIME_,'%Y-%m-%d %H:%i:%s') createTime"
                        + " from act_ru_task where PROC_INST_ID_ in (" + in + ")", ids.toArray());
    }

    public List<ActTaskBrief> tasksByProcess(String processInstanceId) {
        return jdbc.query(
                "select ID_ taskId, NAME_ taskName, TASK_DEF_KEY_ taskDefKey, ASSIGNEE_ assignee"
                        + " from act_ru_task where PROC_INST_ID_ = ? order by CREATE_TIME_ asc",
                (rs, i) -> new ActTaskBrief(
                        rs.getString("taskId"),
                        rs.getString("taskName"),
                        rs.getString("taskDefKey"),
                        rs.getString("assignee")),
                processInstanceId);
    }
}
