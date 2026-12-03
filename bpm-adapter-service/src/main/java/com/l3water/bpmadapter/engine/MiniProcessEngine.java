package com.l3water.bpmadapter.engine;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.l3water.act.ActRuntimeStore;

@Service
public class MiniProcessEngine {

    private final JdbcTemplate jdbc;
    private final BpmDefinitionLoader loader;

    private final ActRuntimeStore act;

    @Autowired
    public MiniProcessEngine(@Qualifier("bpmJdbcTemplate") JdbcTemplate bpmJdbcTemplate,
                             BpmDefinitionLoader loader) {
        this(bpmJdbcTemplate, loader, new ActRuntimeStore(bpmJdbcTemplate));
    }

    public MiniProcessEngine(JdbcTemplate bpmJdbcTemplate, BpmDefinitionLoader loader,
                             ActRuntimeStore act) {
        this.jdbc = bpmJdbcTemplate;
        this.loader = loader;
        this.act = act;
    }

    public static class TaskInfo {
        public String taskId;
        public String taskName;
        public String taskDefKey;
        public String processInstanceId;

        public String assignee;
        public boolean ended;
    }

    public static class AdvanceResult {
        public String processInstanceId;
        public final List<TaskInfo> tasks = new ArrayList<>();
        public boolean ended;

        public boolean waiting;

        public SignProgress sign;
    }

    @Transactional
    public AdvanceResult start(String versionId, String businessKey, String startUserId, Map<String, Object> vars) {

        String effectiveVersionId = loader.resolveForStart(versionId);
        BpmnProcess proc = loader.byVersionId(effectiveVersionId);
        String procInstId = UUID.randomUUID().toString();
        Timestamp now = now();

        act.insertInstanceHistory(procInstId, businessKey, proc.procDefId, now, startUserId,
                proc.startId(), proc.name);

        act.insertRootExecution(procInstId, businessKey, proc.procDefId, proc.startId());

        for (Map.Entry<String, Object> e : vars.entrySet()) {
            writeVariable(procInstId, procInstId, e.getKey(), e.getValue());
        }

        AdvanceResult r = new AdvanceResult();
        r.processInstanceId = procInstId;
        advanceFrom(proc, procInstId, procInstId, proc.startId(), vars, now, r.tasks);
        r.ended = !instanceActive(procInstId);
        return r;
    }

    @Transactional
    public AdvanceResult complete(String taskId, String userId, Map<String, Object> vars) {
        assertNotSuspended(taskId);
        Map<String, Object> task = act.taskRow(taskId);
        String procInstId = str(task.get("PROC_INST_ID_"));
        String execId = str(task.get("EXECUTION_ID_"));
        String procDefId = str(task.get("PROC_DEF_ID_"));
        String nodeId = str(task.get("TASK_DEF_KEY_"));
        BpmnProcess proc = loader.byProcDefId(procDefId);

        if (task.get("ASSIGNEE_") == null && userId != null && !userId.isBlank()) {
            claim(taskId, userId);
        }

        Map<String, Object> merged = new HashMap<>(loadVariables(procInstId));
        if (vars != null) {
            merged.putAll(vars);
        }
        for (Map.Entry<String, Object> e : merged.entrySet()) {
            writeVariable(execId, procInstId, e.getKey(), e.getValue());
        }

        Timestamp now = now();
        Long dur = durationOf(taskId, now);
        act.closeTaskHistory(taskId, now, dur);
        act.deleteTask(taskId);

        act.deleteCandidateLinks(taskId);

        AdvanceResult r = new AdvanceResult();
        r.processInstanceId = procInstId;
        if (afterSignDone(proc, taskId, nodeId, now, r)) {
            r.ended = false;
            return r;
        }

        act.closeActivity(execId, nodeId, now, dur);
        advanceFrom(proc, procInstId, execId, nodeId, merged, now, r.tasks);
        r.ended = !instanceActive(procInstId);
        return r;
    }

    @Transactional
    public void claim(String taskId, String userId) {
        assertNotSuspended(taskId);
        act.assignTask(taskId, userId);
        act.claimTaskHistory(taskId, userId, now());
    }

    @Transactional
    public void terminate(String processInstanceId) {
        terminate(processInstanceId, "流程终止");
    }

    @Transactional
    public void terminate(String processInstanceId, String reason) {
        String why = reason == null || reason.isBlank() ? "流程终止" : reason.trim();
        Timestamp now = now();
        act.closeInstance(processInstanceId, now, why);
        act.closeAllTaskHistory(processInstanceId, now, why);
        act.closeAllActivities(processInstanceId, now);
        act.deleteTasksOf(processInstanceId);
        act.deleteVariablesOf(processInstanceId);
        act.deleteLinksOf(processInstanceId);
        act.deleteExecutionsOf(processInstanceId);

        jdbc.update("update bpm_task_sign set STATUS = 'skipped', END_TIME = ?"
                + " where PROC_INST_ID = ? and STATUS = 'pending'", now, processInstanceId);
    }

    public boolean taskExists(String taskId) {
        return act.taskExists(taskId);
    }

    public List<Map<String, Object>> runtimeTasks(String assignee, String processInstanceId, String businessKey) {
        return runtimeTasks(assignee, processInstanceId, businessKey, null);
    }

    public List<Map<String, Object>> runtimeTasks(String assignee, String processInstanceId,
                                                  String businessKey, String versionId) {
        List<String> groups = notBlank(assignee) ? groupsOf(assignee) : null;
        List<String> procDefIds = notBlank(versionId) ? loader.procDefIdsOfDefinition(versionId) : null;
        return act.queryRuntimeTasks(assignee, groups, processInstanceId, businessKey, procDefIds);
    }

    public boolean instanceActive(String processInstanceId) {
        return act.instanceRunning(processInstanceId);
    }

    public Map<String, Object> loadVariables(String processInstanceId) {
        Map<String, Object> vars = new HashMap<>();
        for (Map<String, Object> row : act.variablesOf(processInstanceId)) {
            String n = str(row.get("NAME_"));
            String t = row.get("TEXT_") == null ? null : String.valueOf(row.get("TEXT_"));
            vars.put(n, t != null ? t : row.get("LONG_"));
        }
        return vars;
    }

    private void advanceFrom(BpmnProcess proc, String pid, String execId, String fromNodeId,
                             Map<String, Object> vars, Timestamp now, List<TaskInfo> out) {
        for (int guard = 0; guard < 64; guard++) {
            List<BpmnProcess.Flow> outs = proc.outgoing(fromNodeId);
            if (outs.isEmpty()) {
                throw new IllegalStateException("流程节点没有出口流: " + fromNodeId + "（流程 " + proc.name + "）");
            }
            List<BpmnProcess.Flow> chosen = select(proc, fromNodeId, outs, vars);
            if (chosen.size() > 1) {
                List<String> ids = fork(pid, execId, fromNodeId, chosen.size());
                for (int i = 0; i < chosen.size(); i++) {
                    enter(proc, pid, ids.get(i), chosen.get(i).target, vars, now, out);
                }
                return;
            }
            BpmnProcess.Flow f = chosen.get(0);
            String type = proc.typeOf(f.target);
            if (type == null) {

                throw new IllegalStateException("流程节点引擎不支持: " + f.target
                        + "（流程 " + proc.name + "）—— 请在设计器里改为 userTask/网关/结束事件");
            }
            if (isGateway(type)) {
                if (proc.inDegree(f.target) > 1) {
                    joinArrive(proc, pid, execId, f.target, vars, now, out);
                    return;
                }
                fromNodeId = f.target;
                continue;
            }
            if ("endEvent".equals(type)) {
                endToken(proc, pid, execId, f.target, now);
                return;
            }
            out.addAll(createTasks(proc, pid, execId, f.target, now, null));
            return;
        }
        throw new IllegalStateException("网关推进超过 64 步，疑似成环: " + proc.name);
    }

    private void enter(BpmnProcess proc, String pid, String execId, String nodeId,
                       Map<String, Object> vars, Timestamp now, List<TaskInfo> out) {
        String type = proc.typeOf(nodeId);
        if (type == null) {
            throw new IllegalStateException("流程节点引擎不支持: " + nodeId + "（流程 " + proc.name + "）");
        }
        if ("endEvent".equals(type)) {
            endToken(proc, pid, execId, nodeId, now);
            return;
        }
        if (isGateway(type)) {
            if (proc.inDegree(nodeId) > 1) {
                joinArrive(proc, pid, execId, nodeId, vars, now, out);
                return;
            }
            advanceFrom(proc, pid, execId, nodeId, vars, now, out);
            return;
        }
        out.addAll(createTasks(proc, pid, execId, nodeId, now, null));
    }

    private List<BpmnProcess.Flow> select(BpmnProcess proc, String nodeId,
                                         List<BpmnProcess.Flow> outs, Map<String, Object> vars) {
        String type = proc.typeOf(nodeId);
        if ("parallelGateway".equals(type)) {
            return outs;
        }
        if ("inclusiveGateway".equals(type)) {
            List<BpmnProcess.Flow> hit = new ArrayList<>();
            for (BpmnProcess.Flow f : outs) {
                if (notBlank(f.condition) && BpmnProcess.conditionTrue(f.condition, vars)) {
                    hit.add(f);
                }
            }
            if (hit.isEmpty()) {
                for (BpmnProcess.Flow f : outs) {
                    if (!notBlank(f.condition)) {
                        return List.of(f);
                    }
                }
                throw new IllegalStateException("包容网关无可用分支: " + nodeId
                        + "（变量 " + vars + "）—— 条件未命中且没有默认流");
            }
            return hit;
        }
        for (BpmnProcess.Flow f : outs) {
            if (notBlank(f.condition) && BpmnProcess.conditionTrue(f.condition, vars)) {
                return List.of(f);
            }
        }
        for (BpmnProcess.Flow f : outs) {
            if (!notBlank(f.condition)) {
                return List.of(f);
            }
        }
        throw new IllegalStateException("网关无可用分支: " + nodeId
                + "（变量 " + vars + "）—— 条件未命中且没有默认流");
    }

    private List<String> fork(String pid, String execId, String gatewayId, int n) {
        if (act.countParentLinked(execId) > 0) {
            throw new IllegalStateException("暂不支持嵌套并行：分支内再次分叉（网关 " + gatewayId + "）");
        }
        if (act.countChildExecutions(execId) > 0) {
            throw new IllegalStateException("暂不支持同一 token 连续分叉（网关 " + gatewayId + "）");
        }
        Map<String, Object> root = act.executionRoot(execId);
        String businessKey = str(root.get("BUSINESS_KEY_"));
        String procDefId = str(root.get("PROC_DEF_ID_"));

        List<String> ids = new ArrayList<>();
        ids.add(execId);
        for (int i = 1; i < n; i++) {
            String id = UUID.randomUUID().toString();
            act.insertChildExecution(id, pid, businessKey, execId, procDefId, gatewayId);
            ids.add(id);
        }
        act.markConcurrentAt(execId, gatewayId);
        return ids;
    }

    private void joinArrive(BpmnProcess proc, String pid, String execId, String gatewayId,
                            Map<String, Object> vars, Timestamp now, List<TaskInfo> out) {
        act.parkAt(execId, gatewayId);

        List<Map<String, Object>> tokens = act.executionsOf(pid);
        for (Map<String, Object> t : tokens) {
            boolean active = t.get("IS_ACTIVE_") != null && ((Number) t.get("IS_ACTIVE_")).intValue() != 0;
            if (active || !gatewayId.equals(str(t.get("ACT_ID_")))) {
                return;
            }
        }

        String survivor = null;
        for (Map<String, Object> t : tokens) {
            if (str(t.get("PARENT_ID_")) == null) {
                survivor = str(t.get("ID_"));
                break;
            }
        }
        if (survivor == null && !tokens.isEmpty()) {
            survivor = str(tokens.get(0).get("ID_"));
        }
        for (Map<String, Object> t : tokens) {
            String id = str(t.get("ID_"));
            if (id != null && !id.equals(survivor)) {
                act.deleteExecution(id);
            }
        }
        act.reviveAt(survivor, gatewayId);
        advanceFrom(proc, pid, survivor, gatewayId, vars, now, out);
    }

    private List<TaskInfo> createTasks(BpmnProcess proc, String pid, String execId, String nodeId,
                                       Timestamp now, String operator) {
        act.moveTo(execId, nodeId);
        openActinst(proc, pid, execId, nodeId, now);
        applyNodeVariables(proc, pid, execId, nodeId);

        BpmnProcess.CountersignRule cs = proc.countersignOf(nodeId);
        if (cs == null || cs.problem() != null) {
            return List.of(createSingleTask(proc, pid, execId, nodeId, now, null, null));
        }
        String group = UUID.randomUUID().toString();
        List<TaskInfo> made = new ArrayList<>();
        for (String signer : cs.signers) {
            TaskInfo t = createSingleTask(proc, pid, execId, nodeId, now, signer, null);
            insertSign(group, t.taskId, pid, proc.procDefId, nodeId, signer, "countersign", operator, now);
            made.add(t);
        }
        return made;
    }

    private void openActinst(BpmnProcess proc, String pid, String execId, String nodeId, Timestamp now) {
        if (act.hasOpenActivity(execId, nodeId)) {
            return;
        }
        act.insertActivity(proc.procDefId, pid, execId, nodeId, proc.nameOf(nodeId), "userTask", now);
    }

    private TaskInfo createSingleTask(BpmnProcess proc, String pid, String execId, String nodeId,
                                      Timestamp now, String assigneeOverride, String parentTaskId) {
        String taskId = UUID.randomUUID().toString();

        BpmnProcess.AssigneeRule rule = proc.assigneeOf(nodeId);
        String assignee = assigneeOverride;
        String candidateGroup = null;
        if (assignee == null && rule != null) {
            if ("user".equals(rule.type)) {
                assignee = rule.value;
            } else if ("starter".equals(rule.type)) {
                assignee = starterOf(pid);
            } else if ("group".equals(rule.type)) {
                candidateGroup = rule.value;
            }
        }

        act.insertTask(taskId, execId, pid, proc.procDefId, proc.nameOf(nodeId), parentTaskId,
                nodeId, assignee, now);
        act.insertTaskHistory(taskId, proc.procDefId, nodeId, pid, execId, proc.nameOf(nodeId),
                parentTaskId, assignee, now);

        if (candidateGroup != null && !candidateGroup.isBlank()) {
            act.insertCandidateGroup(taskId, pid, proc.procDefId, candidateGroup);
            act.insertCandidateGroupHistory(taskId, pid, candidateGroup);
        }

        TaskInfo t = new TaskInfo();
        t.taskId = taskId;
        t.taskDefKey = nodeId;
        t.taskName = proc.nameOf(nodeId);
        t.processInstanceId = pid;
        t.assignee = assignee;
        return t;
    }

    public static class SignProgress {
        public String signGroup;

        public String mode = "single";
        public double ratio;

        public int required = 1;
        public int total = 1;
        public int done;
        public int pending;
        public final List<Map<String, Object>> signers = new ArrayList<>();
    }

    private void insertSign(String group, String taskId, String pid, String procDefId, String nodeId,
                            String signer, String type, String operator, Timestamp now) {
        jdbc.update("insert into bpm_task_sign (ID, SIGN_GROUP, TASK_ID, PROC_INST_ID, PROC_DEF_ID, ACT_ID,"
                + " SIGNER, SIGN_TYPE, STATUS, CREATE_USER, CREATE_TIME) values (?,?,?,?,?,?,?,?, 'pending',?,?)",
                UUID.randomUUID().toString(), group, taskId, pid, procDefId, nodeId, signer, type, operator, now);
    }

    private String signGroupOf(String taskId) {
        List<String> rows = jdbc.query("select SIGN_GROUP from bpm_task_sign where TASK_ID = ?",
                (rs, i) -> rs.getString(1), taskId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public SignProgress signProgressOf(String taskId) {
        SignProgress p = new SignProgress();
        String group = signGroupOf(taskId);
        if (group == null) {
            Map<String, Object> row = null;
            try {
                row = act.signerSourceFromRuntime(taskId);
            } catch (RuntimeException ignored) {

                List<Map<String, Object>> hi = act.signerSourceFromHistory(taskId);
                if (!hi.isEmpty()) {
                    Map<String, Object> h = hi.get(0);
                    p.done = h.get("endTime") == null ? 0 : 1;
                    p.pending = 1 - p.done;
                    p.signers.add(signerRow(h.get("taskId"), h.get("assignee"), "single",
                            p.done == 1 ? "done" : "pending", h.get("createTime"), h.get("endTime")));
                }
                return p;
            }
            p.pending = 1;
            p.signers.add(signerRow(row.get("taskId"), row.get("assignee"), "single", "pending",
                    row.get("createTime"), null));
            return p;
        }

        p.signGroup = group;
        p.total = 0;
        Map<String, Object> head = jdbc.queryForMap(
                "select PROC_DEF_ID procDefId, ACT_ID actId from bpm_task_sign where SIGN_GROUP = ? limit 1", group);
        BpmnProcess.CountersignRule cs = null;
        String procDefId = str(head.get("procDefId"));
        if (procDefId != null && !procDefId.isBlank()) {
            try {
                cs = loader.byProcDefId(procDefId).countersignOf(str(head.get("actId")));
            } catch (RuntimeException ignored) {

            }
        }
        p.mode = cs != null ? cs.mode : "all";
        p.ratio = cs != null ? cs.ratio : 0;
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select TASK_ID taskId, SIGNER signer, SIGN_TYPE signType, STATUS status,"
                        + " CREATE_TIME createTime, END_TIME endTime from bpm_task_sign"
                        + " where SIGN_GROUP = ? order by CREATE_TIME asc, TASK_ID asc", group);
        for (Map<String, Object> r : rows) {
            p.total++;
            if ("done".equals(str(r.get("status")))) {
                p.done++;
            } else if ("pending".equals(str(r.get("status")))) {
                p.pending++;
            }
            p.signers.add(signerRow(r.get("taskId"), r.get("signer"), str(r.get("signType")),
                    str(r.get("status")), r.get("createTime"), r.get("endTime")));
        }
        p.required = cs != null ? cs.required() : p.total;
        if (p.required > p.total) {
            p.required = p.total;
        }
        return p;
    }

    private static Map<String, Object> signerRow(Object taskId, Object signer, String signType,
                                                 String status, Object createTime, Object endTime) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("taskId", taskId == null ? null : String.valueOf(taskId));
        m.put("signer", signer == null ? null : String.valueOf(signer));
        m.put("signType", signType);
        m.put("status", status);
        m.put("createTime", createTime == null ? null : String.valueOf(createTime));
        m.put("endTime", endTime == null ? null : String.valueOf(endTime));
        return m;
    }

    @Transactional
    public AddSignResult addSigner(String taskId, String toUserId, String operator) {
        assertNotSuspended(taskId);
        List<Map<String, Object>> rows = act.signerTaskRows(taskId);
        if (rows.isEmpty()) {
            throw new IllegalStateException("任务不存在或已办理：" + taskId);
        }
        Map<String, Object> task = rows.get(0);
        String pid = str(task.get("pid"));
        String execId = str(task.get("execId"));
        String nodeId = str(task.get("nodeId"));
        String procDefId = str(task.get("procDefId"));
        BpmnProcess proc = loader.byProcDefId(procDefId);
        Timestamp now = now();

        String group = signGroupOf(taskId);
        String assignee = str(task.get("assignee"));
        if (group != null) {
            List<String> already = jdbc.query(
                    "select SIGNER from bpm_task_sign where SIGN_GROUP = ? and STATUS = 'pending'",
                    (rs, i) -> rs.getString(1), group);
            if (already.contains(toUserId)) {
                throw new IllegalStateException("该用户已在会签名单中：" + toUserId);
            }
        } else {
            if (assignee == null || assignee.isBlank()) {
                claim(taskId, operator);
                assignee = operator;
            }
            group = UUID.randomUUID().toString();

            insertSign(group, taskId, pid, procDefId, nodeId, assignee, "countersign", operator,
                    task.get("createTime") instanceof Timestamp ts ? ts : now);
        }

        TaskInfo added = createSingleTask(proc, pid, execId, nodeId, now, toUserId, taskId);
        insertSign(group, added.taskId, pid, procDefId, nodeId, toUserId, "addsign", operator, now);
        AddSignResult result = new AddSignResult();
        result.taskId = added.taskId;
        result.sign = signProgressOf(taskId);
        return result;
    }

    public static class AddSignResult {
        public String taskId;
        public SignProgress sign;
    }

    @Transactional
    public void resign(String taskId, String toUserId) {
        jdbc.update("update bpm_task_sign set SIGNER = ? where TASK_ID = ? and STATUS = 'pending'",
                toUserId, taskId);
    }

    private boolean afterSignDone(BpmnProcess proc, String taskId, String nodeId, Timestamp now,
                                 AdvanceResult r) {
        String group = signGroupOf(taskId);
        if (group == null) {
            return false;
        }
        jdbc.update("update bpm_task_sign set STATUS = 'done', END_TIME = ? where TASK_ID = ?", now, taskId);
        SignProgress p = signProgressOf(taskId);
        BpmnProcess.CountersignRule cs = proc.countersignOf(nodeId);
        int required = cs != null ? cs.required() : p.total;
        if (p.done < required) {
            r.waiting = true;
            r.sign = p;
            return true;
        }
        if (p.pending > 0) {
            closeRemainingSigners(group, now, cs != null && "ratio".equals(cs.mode)
                    ? "会签达到通过比例，剩余任务关闭" : "会签已完成，剩余任务关闭");
        }
        r.sign = signProgressOf(taskId);
        return false;
    }

    private void closeRemainingSigners(String group, Timestamp now, String reason) {
        List<Map<String, Object>> pending = jdbc.queryForList(
                "select TASK_ID taskId from bpm_task_sign where SIGN_GROUP = ? and STATUS = 'pending'", group);
        for (Map<String, Object> row : pending) {
            String id = str(row.get("taskId"));
            if (id == null) {
                continue;
            }
            act.skipTask(id, now, reason);
        }
    }

    private void endToken(BpmnProcess proc, String pid, String execId, String endNodeId, Timestamp now) {
        act.insertEndActivity(proc.procDefId, pid, execId, endNodeId, proc.nameOf(endNodeId), now);
        act.deleteExecution(execId);
        if (act.remainingExecutions(pid) > 0) {
            return;
        }
        act.finishInstance(pid, endNodeId, now, 0);
        act.deleteTasksOf(pid);
        act.deleteVariablesOf(pid);
        act.deleteLinksOf(pid);

    }

    private void applyNodeVariables(BpmnProcess proc, String pid, String execId, String nodeId) {
        Map<String, String> nodeVars = proc.variablesOf(nodeId);
        if (nodeVars.isEmpty()) {
            return;
        }
        Map<String, Object> existing = loadVariables(pid);
        for (Map.Entry<String, String> entry : nodeVars.entrySet()) {
            if (!existing.containsKey(entry.getKey())) {
                writeVariable(execId, pid, entry.getKey(), entry.getValue());
            }
        }
    }

    private void writeVariable(String execId, String procInstId, String name, Object value) {
        String s = value == null ? null : String.valueOf(value);
        act.upsertVariable(execId, procInstId, name, s);
    }

    private void assertNotSuspended(String taskId) {
        Integer state = act.taskSuspensionState(taskId);
        if (state != null && state == 2) {
            throw new IllegalStateException("流程实例已挂起，请先恢复后再办理");
        }
    }

    private String starterOf(String processInstanceId) {
        return act.instanceStarter(processInstanceId);
    }

    private List<String> groupsOf(String userId) {
        return jdbc.query("with recursive g as ("
                        + " select GROUPID from sys_group_member where MEMBERTYPE = 'U' and MEMBERID = ?"
                        + " union"
                        + " select m.GROUPID from sys_group_member m join g on m.MEMBERID = g.GROUPID"
                        + " and m.MEMBERTYPE = 'G'"
                        + ") select GROUPID from g",
                (rs, i) -> rs.getString(1), userId);
    }

    private Long durationOf(String taskId, Timestamp now) {
        java.sql.Timestamp start = act.taskStartTime(taskId);
        return start == null ? 0L : (now.getTime() - start.getTime());
    }

    private static boolean isGateway(String type) {
        return "exclusiveGateway".equals(type) || "inclusiveGateway".equals(type)
                || "parallelGateway".equals(type);
    }

    private static Timestamp now() {
        return new Timestamp(System.currentTimeMillis());
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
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
}
