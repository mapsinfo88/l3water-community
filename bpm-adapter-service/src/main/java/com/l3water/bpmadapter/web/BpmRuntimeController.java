package com.l3water.bpmadapter.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.bpmadapter.admin.BpmFormBindingService;
import com.l3water.bpmadapter.engine.BpmDefinitionLoader;
import com.l3water.bpmadapter.engine.BpmnProcess;
import com.l3water.act.ActTaskBrief;
import com.l3water.act.ActRuntimeStore;
import com.l3water.act.ActTaskQueryStore;
import com.l3water.bpmadapter.engine.MiniProcessEngine;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/bpm/runtime")
public class BpmRuntimeController {

    private static final DateTimeFormatter AGENT_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String AGENT_ACTIVE =
            " a.ISENABLE = '1'"
                    + " and (a.STARTTIME is null or a.STARTTIME = ''"
                    + " or a.STARTTIME <= date_format(now(),'%Y-%m-%d %H:%i:%s'))"
                    + " and (a.ENDTIME is null or a.ENDTIME = ''"
                    + " or a.ENDTIME >= date_format(now(),'%Y-%m-%d %H:%i:%s'))";

    private final JdbcTemplate jdbc;
    private final MiniProcessEngine engine;
    private final BpmDefinitionLoader loader;
    private final BpmFormBindingService formBinding;

    private final ActRuntimeStore act;
    private final ActTaskQueryStore taskQueries;

    public BpmRuntimeController(@Qualifier("bpmJdbcTemplate") JdbcTemplate jdbc, MiniProcessEngine engine,
                                BpmDefinitionLoader loader, BpmFormBindingService formBinding) {
        this.jdbc = jdbc;
        this.engine = engine;
        this.loader = loader;
        this.formBinding = formBinding;

        this.taskQueries = new ActTaskQueryStore(jdbc);
        this.act = new ActRuntimeStore(jdbc);
    }

    @GetMapping(value = "/tasks", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> tasks(@RequestParam(required = false) String scope,
                                     @RequestParam(defaultValue = "1") int pageNo,
                                     @RequestParam(defaultValue = "20") int pageSize,
                                     HttpServletRequest request) {
        String userId = currentUser(request);
        if (userId == null) {
            return CodeEnvelope.failed("未登录或会话已失效").toMap();
        }
        String kind = scope == null || scope.isBlank() ? "todo" : scope.trim().toLowerCase();
        int p = Math.max(pageNo, 1);
        int size = Math.min(Math.max(pageSize, 1), 200);

        List<Map<String, Object>> all;
        switch (kind) {
            case "todo":
                all = taskQueries.todo(userId);
                    all.forEach(this::decorateOverdue);
                break;
            case "done":
                all = taskQueries.done(userId);
                break;
            case "started":
                all = taskQueries.started(userId);
                break;
            case "involved":
                all = taskQueries.involved(userId);
                break;

            case "candidate":
                all = taskQueries.candidate(userId);
                    all.forEach(this::decorateOverdue);
                break;
            default:
                return CodeEnvelope.failed("scope 只支持 todo / done / started / involved / candidate").toMap();
        }

        int from = Math.min((p - 1) * size, all.size());
        int to = Math.min(from + size, all.size());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", all.subList(from, to));
        data.put("pageNo", p);
        data.put("pageSize", size);
        data.put("total", all.size());
        data.put("pages", all.isEmpty() ? 0 : (all.size() + size - 1) / size);
        return CodeEnvelope.success(data).toMap();
    }

    @GetMapping(value = "/agents/to-me", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> agentTasksToMe(@RequestParam(defaultValue = "1") int pageNo,
                                              @RequestParam(defaultValue = "20") int pageSize,
                                              HttpServletRequest request) {
        String userId = currentUser(request);
        if (userId == null) {
            return CodeEnvelope.failed("未登录或会话已失效").toMap();
        }
        List<Map<String, Object>> all = taskQueries.agentTasksToMe(userId, AGENT_ACTIVE);
        return pageOf(all, pageNo, pageSize).toMap();
    }

    @GetMapping(value = "/agents/from-me", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> agentTasksFromMe(@RequestParam(defaultValue = "1") int pageNo,
                                                @RequestParam(defaultValue = "20") int pageSize,
                                                HttpServletRequest request) {
        String userId = currentUser(request);
        if (userId == null) {
            return CodeEnvelope.failed("未登录或会话已失效").toMap();
        }
        List<Map<String, Object>> all = taskQueries.agentTasksFromMe(userId, AGENT_ACTIVE);
        for (Map<String, Object> row : all) {
            row.put("agentNames", agentNamesFor(userId,
                    row.get("procDefId") == null ? null : String.valueOf(row.get("procDefId"))));
        }
        return pageOf(all, pageNo, pageSize).toMap();
    }

    @GetMapping(value = "/agents/logs", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> agentLogs(@RequestParam(required = false) String direction,
                                         @RequestParam(defaultValue = "1") int pageNo,
                                         @RequestParam(defaultValue = "20") int pageSize,
                                         HttpServletRequest request) {
        String userId = currentUser(request);
        if (userId == null) {
            return CodeEnvelope.failed("未登录或会话已失效").toMap();
        }
        boolean fromMe = "fromMe".equalsIgnoreCase(direction == null ? "" : direction.trim());
        List<Map<String, Object>> all = taskQueries.agentLogs(userId, fromMe);
        return pageOf(all, pageNo, pageSize).toMap();
    }

    @GetMapping(value = "/tasks/{taskId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> detail(@PathVariable String taskId, HttpServletRequest request) {
        String userId = currentUser(request);
        List<Map<String, Object>> rows = taskQueries.taskDetailRow(taskId);
        if (rows.isEmpty()) {
            return CodeEnvelope.failed("任务不存在或已办理：" + taskId).toMap();
        }
        Map<String, Object> data = new LinkedHashMap<>(rows.get(0));
        data.put("candidates", taskQueries.candidates(taskId));
        data.put("operable", canOperate(taskId, userId));
        data.put("comments", taskQueries.comments(taskId));

        data.put("sign", signMap(engine.signProgressOf(taskId)));

        data.put("form", formBinding.formOfTask(
                str(data.get("procDefId")), str(data.get("taskDefKey"))));
        decorateOverdue(data);
        return CodeEnvelope.success(data).toMap();
    }

    @PostMapping(value = "/tasks/{taskId}/claim", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> claim(@PathVariable String taskId, HttpServletRequest request) {
        String userId = currentUser(request);
        if (!canOperate(taskId, userId)) {
            return CodeEnvelope.failed("无权签收该任务：只能签收自己或候选组的任务").toMap();
        }
        try {
            engine.claim(taskId, userId);
        } catch (RuntimeException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("taskId", taskId);
        data.put("assignee", userId);
        return CodeEnvelope.success(data).toMap();
    }

    @PostMapping(value = "/tasks/{taskId}/complete", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> complete(@PathVariable String taskId,
                                        @RequestBody(required = false) Map<String, Object> body,
                                        HttpServletRequest request) {
        String userId = currentUser(request);
        if (!canOperate(taskId, userId)) {
            return CodeEnvelope.failed("无权办理该任务：只能办理自己或候选组的任务").toMap();
        }

        String originalAssignee = null;
        String taskProcDefId = null;
        String taskProcInstId = null;
        List<Map<String, Object>> origin = taskQueries.taskOrigin(taskId);
        if (!origin.isEmpty()) {
            originalAssignee = str(origin.get(0).get("assignee"));
            taskProcDefId = str(origin.get(0).get("procDefId"));
            taskProcInstId = str(origin.get(0).get("processInstanceId"));
        }
        Object comment = body == null ? null : body.get("comment");
        Map<String, Object> vars = new LinkedHashMap<>();
        Object rawVars = body == null ? null : body.get("vars");
        if (rawVars instanceof Map) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) rawVars).entrySet()) {
                vars.put(String.valueOf(e.getKey()), e.getValue());
            }
        }
        try {
            MiniProcessEngine.AdvanceResult result = engine.complete(taskId, userId, vars);
            writeComment(taskId, result.processInstanceId, userId, comment);
            if (originalAssignee != null && !originalAssignee.equals(userId)
                    && isAgentFor(originalAssignee, userId, taskProcDefId)) {
                writeAgentLog(taskId, taskProcInstId, taskProcDefId, originalAssignee, userId);
            }
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("processInstanceId", result.processInstanceId);
            data.put("ended", result.ended);
            data.put("tasks", result.tasks);

            data.put("waiting", result.waiting);
            data.put("sign", result.sign == null ? null : signMap(result.sign));
            return CodeEnvelope.success(data).toMap();
        } catch (RuntimeException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @PostMapping(value = "/tasks/{taskId}/add-signer", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> addSigner(@PathVariable String taskId,
                                         @RequestBody(required = false) Map<String, Object> body,
                                         HttpServletRequest request) {
        String userId = currentUser(request);
        if (!canOperate(taskId, userId)) {
            return CodeEnvelope.failed("无权加签该任务：只能给自己或候选组的任务加签").toMap();
        }
        Object to = body == null ? null : body.get("toUserId");
        String toUserId = to == null ? "" : String.valueOf(to).trim();
        if (toUserId.isEmpty()) {
            return CodeEnvelope.failed("toUserId 不能为空").toMap();
        }
        Integer exists = jdbc.queryForObject("select count(*) from sys_user where ID = ?",
                Integer.class, toUserId);
        if (exists == null || exists == 0) {
            return CodeEnvelope.failed("目标办理人不存在：" + toUserId).toMap();
        }
        String pid = taskQueries.taskProcessInstanceId(taskId);
        if (pid == null) {
            return CodeEnvelope.failed("任务不存在或已办理：" + taskId).toMap();
        }
        try {
            MiniProcessEngine.AddSignResult result = engine.addSigner(taskId, toUserId, userId);
            Object comment = body.get("comment");
            writeComment(taskId, pid, userId,
                    comment == null || String.valueOf(comment).isBlank()
                            ? "加签给 " + toUserId : String.valueOf(comment));
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("taskId", result.taskId);
            data.put("parentTaskId", taskId);
            data.put("signGroup", result.sign == null ? null : result.sign.signGroup);
            data.put("sign", signMap(result.sign));
            return CodeEnvelope.success(data).toMap();
        } catch (RuntimeException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @GetMapping(value = "/tasks/{taskId}/signers", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> signers(@PathVariable String taskId) {
        return CodeEnvelope.success(signMap(engine.signProgressOf(taskId))).toMap();
    }

    @PostMapping(value = "/tasks/{taskId}/transfer", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> transfer(@PathVariable String taskId,
                                        @RequestBody(required = false) Map<String, Object> body,
                                        HttpServletRequest request) {
        String userId = currentUser(request);
        if (!canOperate(taskId, userId)) {
            return CodeEnvelope.failed("无权转办该任务：只能转办自己或候选组的任务").toMap();
        }
        Object to = body == null ? null : body.get("toUserId");
        String toUserId = to == null ? "" : String.valueOf(to).trim();
        if (toUserId.isEmpty()) {
            return CodeEnvelope.failed("toUserId 不能为空").toMap();
        }
        Integer exists = jdbc.queryForObject("select count(*) from sys_user where ID = ?",
                Integer.class, toUserId);
        if (exists == null || exists == 0) {
            return CodeEnvelope.failed("目标办理人不存在：" + toUserId).toMap();
        }
        String pid = taskQueries.taskProcessInstanceId(taskId);
        if (pid == null) {
            return CodeEnvelope.failed("任务不存在或已办理：" + taskId).toMap();
        }
        act.transferTask(taskId, toUserId);

        engine.resign(taskId, toUserId);
        Object comment = body.get("comment");
        writeComment(taskId, pid, userId, comment == null ? "转办给 " + toUserId : String.valueOf(comment));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("taskId", taskId);
        data.put("assignee", toUserId);
        return CodeEnvelope.success(data).toMap();
    }

    @PostMapping(value = "/tasks/{taskId}/remind", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> remind(@PathVariable String taskId,
                                      @RequestBody(required = false) Map<String, Object> body,
                                      HttpServletRequest request) {
        String userId = currentUser(request);
        if (userId == null) {
            return CodeEnvelope.failed("未登录或会话已失效").toMap();
        }
        List<Map<String, Object>> rows = taskQueries.remindRow(taskId);
        if (rows.isEmpty()) {
            return CodeEnvelope.failed("任务不存在或已办理：" + taskId).toMap();
        }
        Map<String, Object> row = rows.get(0);
        String procDefId = str(row.get("procDefId"));
        String taskDefKey = str(row.get("taskDefKey"));
        BpmnProcess.OverdueRule rule;
        try {
            rule = loader.byProcDefId(procDefId).overdueOf(taskDefKey);
        } catch (RuntimeException e) {
            return CodeEnvelope.failed("流程定义不可用：" + e.getMessage()).toMap();
        }
        if (rule == null) {
            return CodeEnvelope.failed("该节点未配置任务催办规则").toMap();
        }
        if (!rule.users.isEmpty() && !rule.users.contains(userId)) {
            return CodeEnvelope.failed("无权催办：仅配置的催办人可操作").toMap();
        }
        long age = row.get("ageMinutes") instanceof Number n ? n.longValue() : 0L;
        if (age < rule.days * 1440L) {
            return CodeEnvelope.failed("任务尚未超时（配置 " + rule.days + " 天，已过 "
                    + (age / 60) + " 小时）").toMap();
        }
        Object rawComment = body == null ? null : body.get("comment");
        String comment = rawComment == null || String.valueOf(rawComment).isBlank()
                ? "任务已超时，请尽快办理" : String.valueOf(rawComment).trim();
        writeCommentAction(taskId, str(row.get("processInstanceId")), userId, comment, "remind");

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("taskId", taskId);
        data.put("overdueDays", rule.days);
        data.put("ageMinutes", age);
        data.put("remindUsers", rule.users);
        return CodeEnvelope.success(data).toMap();
    }

    @GetMapping(value = "/tasks/by-process", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<RuntimeTaskView> tasksByProcess(@RequestParam("processInstanceId") String processInstanceId) {
        if (processInstanceId == null || processInstanceId.isBlank()) {
            return List.of();
        }
        List<RuntimeTaskView> out = new ArrayList<>();
        for (ActTaskBrief row : taskQueries.tasksByProcess(processInstanceId)) {
            out.add(new RuntimeTaskView(row.taskId(), row.taskName(), row.taskDefKey(), row.assignee()));
        }
        return out;
    }

    @PostMapping(value = "/tasks/{taskId}/system-comment", produces = MediaType.APPLICATION_JSON_VALUE)
    public ActionResult systemComment(@PathVariable String taskId,
                                      @RequestParam("message") String message,
                                      @RequestParam(value = "action", defaultValue = "remind") String action) {
        if (message == null || message.isBlank()) {
            return ActionResult.fail("message 不能为空");
        }
        String pid = taskQueries.taskProcessInstanceId(taskId);
        if (pid == null) {
            return ActionResult.fail("任务不存在或已办理：" + taskId);
        }
        act.insertComment(taskId, pid, "system", action, message.trim());
        return ActionResult.ok();
    }

    private void decorateOverdue(Map<String, Object> row) {
        String procDefId = str(row.get("procDefId"));
        long age = row.get("ageMinutes") instanceof Number n ? n.longValue() : 0L;
        row.remove("ageMinutes");
        Integer days = null;
        boolean overdue = false;
        List<String> users = List.of();
        if (procDefId != null) {
            try {
                BpmnProcess.OverdueRule rule = loader.byProcDefId(procDefId)
                        .overdueOf(str(row.get("taskDefKey")));
                if (rule != null) {
                    days = rule.days;
                    users = rule.users;
                    overdue = age >= rule.days * 1440L;
                }
            } catch (RuntimeException ignored) {

            }
        }
        row.put("overdueDays", days);
        row.put("overdue", overdue);
        row.put("remindUsers", users);
    }

    private static Map<String, Object> signMap(MiniProcessEngine.SignProgress p) {
        if (p == null) {
            return null;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("signGroup", p.signGroup);
        m.put("mode", p.mode);
        m.put("ratio", p.ratio);
        m.put("required", p.required);
        m.put("total", p.total);
        m.put("done", p.done);
        m.put("pending", p.pending);
        m.put("signers", p.signers);
        return m;
    }

    private void writeComment(String taskId, String processInstanceId, String userId, Object comment) {
        if (comment == null || String.valueOf(comment).isBlank()) {
            return;
        }
        writeCommentAction(taskId, processInstanceId, userId, String.valueOf(comment).trim(), "comment");
    }

    private void writeCommentAction(String taskId, String processInstanceId, String userId,
                                    String message, String action) {
        act.insertComment(taskId, processInstanceId, userId, action, message);
    }

    private boolean isAgentFor(String principal, String userId, String procDefId) {
        if (principal == null || principal.isBlank() || userId == null || procDefId == null) {
            return false;
        }
        Integer hit = jdbc.queryForObject(
                "select count(*) from sys_user_agent a where a.USERID = ? and" + AGENT_ACTIVE
                        + " and concat(',', replace(a.AGENTUSERIDS,' ',''), ',') like concat('%,', ?, ',%')"
                        + " and (a.ISGLOBAL = '1' or exists (select 1 from sys_user_agent_version av"
                        + " join bpm_definition_version v on v.VERSIONID = av.VERSIONID"
                        + " where av.AGENTID = a.AGENTID and v.ACTDEFID = ?))",
                Integer.class, principal, userId, procDefId);
        return hit != null && hit > 0;
    }

    private List<String> agentNamesFor(String principal, String procDefId) {
        if (procDefId == null) {
            return List.of();
        }
        return jdbc.query(
                "select distinct u.REALNAME from sys_user_agent a join sys_user u"
                        + " on concat(',', replace(a.AGENTUSERIDS,' ',''), ',') like concat('%,', u.ID, ',%')"
                        + " where a.USERID = ? and" + AGENT_ACTIVE
                        + " and (a.ISGLOBAL = '1' or exists (select 1 from sys_user_agent_version av"
                        + " join bpm_definition_version v on v.VERSIONID = av.VERSIONID"
                        + " where av.AGENTID = a.AGENTID and v.ACTDEFID = ?))",
                (rs, i) -> rs.getString(1), principal, procDefId);
    }

    private void writeAgentLog(String taskId, String processInstanceId, String procDefId,
                               String originalUserId, String agentUserId) {
        String versionId = jdbc.query(
                "select VERSIONID from bpm_definition_version where ACTDEFID = ? limit 1",
                rs -> rs.next() ? rs.getString(1) : null, procDefId);
        jdbc.update("insert into bpm_task_agentlog (ID, TASKID, ACTPROCESSID, ACTDEFID,"
                        + " PROCESSVERSIONID, ORIGINALUSERID, AGENTUSERID, AGENTTYPE, AGENTALLOCATIONTIME)"
                        + " values (?,?,?,?,?,?,?,?,?)",
                UUID.randomUUID().toString(), taskId, processInstanceId, procDefId,
                versionId, originalUserId, agentUserId, "1",
                LocalDateTime.now().format(AGENT_TIME));
    }

    private static CodeEnvelope pageOf(List<Map<String, Object>> all, int pageNo, int pageSize) {
        int p = Math.max(pageNo, 1);
        int size = Math.min(Math.max(pageSize, 1), 200);
        int from = Math.min((p - 1) * size, all.size());
        int to = Math.min(from + size, all.size());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", all.subList(from, to));
        data.put("pageNo", p);
        data.put("pageSize", size);
        data.put("total", all.size());
        data.put("pages", all.isEmpty() ? 0 : (all.size() + size - 1) / size);
        return CodeEnvelope.success(data);
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private boolean canOperate(String taskId, String userId) {
        if (userId == null) {
            return false;
        }
        List<Map<String, Object>> rows = taskQueries.taskAssigneeAndDef(taskId);
        if (rows.isEmpty()) {
            return false;
        }
        String assignee = rows.get(0).get("assignee") == null ? null : String.valueOf(rows.get(0).get("assignee"));
        if (assignee == null || assignee.isBlank() || assignee.equals(userId)) {
            return true;
        }

        if (isAgentFor(assignee, userId, str(rows.get(0).get("procDefId")))) {
            return true;
        }

        if (taskQueries.candidateCountByUser(taskId, userId) > 0) {
            return true;
        }
        List<String> groups = taskQueries.groupsOf(userId);
        if (groups.isEmpty()) {
            return false;
        }
        return taskQueries.candidateCountByGroups(taskId, groups) > 0;
    }

    private static String currentUser(HttpServletRequest request) {
        Object v = request == null ? null : request.getAttribute("l3.user");
        return v == null ? null : String.valueOf(v);
    }
}
