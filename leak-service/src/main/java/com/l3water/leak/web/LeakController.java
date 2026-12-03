package com.l3water.leak.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.l3water.leak.bpm.BpmClient;
import com.l3water.leak.bpm.LeakTaskIndex;
import com.l3water.leak.query.LeakQueryPort;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LeakController {

    private final LeakQueryPort query;
    private final BpmClient bpm;
    private final LeakTaskIndex taskIndex;
    private final ObjectMapper json = new ObjectMapper();

    private final TransactionTemplate tx;

    @Value("${l3.flow.leak:7bf8e60d-41fd-426e-a6df-bbf77adb560b}")
    private String flowLeak;

    @Autowired
    public LeakController(LeakQueryPort query, BpmClient bpm, LeakTaskIndex taskIndex,
                          ObjectProvider<PlatformTransactionManager> txManager) {
        this.query = query;
        this.bpm = bpm;
        this.taskIndex = taskIndex;
        PlatformTransactionManager m = txManager.getIfAvailable();
        this.tx = m == null ? null : new TransactionTemplate(m);
    }

    @RequestMapping({"/leak/leakstate", "/leak/leakstate.do", "/leak/leakstate.mvc"})
    public List<Map<String, Object>> leakstate(@RequestParam("leaktime") String leaktime,
                                               @RequestParam("username") String username) {
        String month = leaktime != null && leaktime.length() >= 7 ? leaktime.substring(0, 7) : "";
        List<Map<String, Object>> rows = query.selectLeakPipeStates(month, username);
        return rows == null ? new ArrayList<>() : rows;
    }

    @RequestMapping({"/leak/getLeakPlanDetailByLeakPlanId",
            "/leak/getLeakPlanDetailByLeakPlanId.do", "/leak/getLeakPlanDetailByLeakPlanId.mvc"})
    public Map<String, Object> leakPlanDetail(@RequestParam("leakPlanId") String leakPlanId) {
        return query.selectLeakPlanDetail(leakPlanId);
    }

    @RequestMapping(value = {"/leak/go2UpdateLeakPlan", "/leak/go2UpdateLeakPlan.do",
            "/leak/go2UpdateLeakPlan.mvc"}, method = RequestMethod.POST)
    public String go2UpdateLeakPlan(@RequestParam Map<String, String> form) {
        String leakPlanId = form.get("leakPlanId");
        if (leakPlanId == null || leakPlanId.isBlank()) {
            return "修改失败";
        }
        Map<String, Object> payload = new LinkedHashMap<>(form);
        return query.updateLeakPlanForm(leakPlanId, payload) > 0 ? "修改成功" : "修改失败";
    }

    @RequestMapping(value = {"/leak/getUserListByDeptId", "/leak/getUserListByDeptId.do",
            "/leak/getUserListByDeptId.mvc"}, method = RequestMethod.POST)
    public List<Map<String, Object>> getUserListByDeptId(@RequestParam("deptId") String deptId) {
        return query.selectUsersByDeptId(deptId);
    }

    @RequestMapping(value = {"/leak/getLeakManGroupMemberByGroupId",
            "/leak/getLeakManGroupMemberByGroupId.do", "/leak/getLeakManGroupMemberByGroupId.mvc"},
            method = RequestMethod.POST)
    public List<Map<String, Object>> getLeakManGroupMemberByGroupId(@RequestParam("groupId") String groupId) {
        return query.selectUsersByGroupId(groupId);
    }

    @RequestMapping(value = {"/leak/groups", "/leak/groups.do", "/leak/groups.mvc"},
            method = RequestMethod.GET)
    public List<Map<String, Object>> leakGroups() {
        return query.selectLeakGroups();
    }

    @RequestMapping(value = {"/leak/getJudgmentWorkFlowTaskId", "/leak/getJudgmentWorkFlowTaskId.do",
            "/leak/getJudgmentWorkFlowTaskId.mvc"}, method = RequestMethod.POST)
    public String getJudgmentWorkFlowTaskId(@RequestParam("taskId") String taskId) {
        try {
            return query.taskExists(taskId) ? "1" : "-1";
        } catch (RuntimeException e) {
            return "-1";
        }
    }

    @RequestMapping(value = {"/leak/getBatchJudgmentWorkFlowTaskId",
            "/leak/getBatchJudgmentWorkFlowTaskId.do", "/leak/getBatchJudgmentWorkFlowTaskId.mvc"},
            method = RequestMethod.POST)
    public String getBatchJudgmentWorkFlowTaskId(@RequestParam("taskIdsStr") String taskIdsStr) {
        if (taskIdsStr == null || taskIdsStr.isBlank()) {
            return "-1";
        }
        List<String> ids = new ArrayList<>();
        for (String s : taskIdsStr.split(",")) {
            if (!s.isBlank()) {
                ids.add(s.trim());
            }
        }
        try {
            return query.allTasksExist(ids) ? "1" : "-1";
        } catch (RuntimeException e) {
            return "-1";
        }
    }

    @RequestMapping(value = {"/leak/go2LeakMobileTask", "/leak/go2LeakMobileTask.do",
            "/leak/go2LeakMobileTask.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2LeakMobileTask(@RequestParam Map<String, String> form,
                                                 HttpServletRequest request) {
        String operating = form.get("operating");
        String leakTaskId = form.get("leakTaskId");
        String leakPlanId = form.get("leakPlanId");
        String taskId = form.get("taskId");
        String taskStatus = form.get("taskStatus");

        if (operating == null || operating.isBlank()) {
            return fail("操作测漏信息失败！传入参数错误");
        }
        if (leakTaskId == null || leakTaskId.isBlank()) {
            return fail("操作测漏信息失败！传入参数LeakTaskId为空！");
        }
        if (leakPlanId == null || leakPlanId.isBlank()) {
            return fail("操作测漏信息失败！传入参数LeakPlanId为空！");
        }
        if (taskId == null || taskId.isBlank()) {
            return fail("操作测漏信息失败！传入参数 TaskId为空 ！");
        }
        if ("submit".equals(operating)) {
            if (taskStatus == null || taskStatus.isBlank()) {
                return fail("操作测漏信息失败！传入参数 TaskStatus为空 ！");
            }

            String status = query.taskStatusValue("3");
            int n = query.updateLeakTaskProgress(leakTaskId, status,
                    form.get("finishRatie"), form.get("notFinishRatie"),
                    form.get("undoneReason"));
            return n > 0 ? success("提交测漏任务信息成功！")
                    : fail("操作测漏信息失败！任务不存在或状态未变化");
        }

        if ("finish".equals(operating)) {
            String engineTaskId = taskIndex.firstTodo(leakPlanId);
            if (engineTaskId != null) {
                Map<String, Object> r = bpm.complete(engineTaskId, userId(request), Map.of());
                if (!"success".equals(r.get("result"))) {
                    return fail("完成测漏任务失败（流程未推进）：" + r.get("message"));
                }
            }
            int n = query.finishLeakTask(leakTaskId, query.taskStatusValue("4"));
            return n > 0 ? success("完成测漏任务信息成功！")
                    : fail("操作测漏任务失败！任务不存在或状态未变化");
        }
        return fail("操作测漏信息失败！该任务不属于你办理或传入TaskId值不正确！");
    }

    public static Map<String, Object> normalizeLeakCreateForm(Map<String, String> form) {
        Map<String, Object> plan = new HashMap<>(form);
        copyFirst(plan, "planBeginTimeString", "planBeginTime");
        copyFirst(plan, "planEndTimeString", "planEndTime");
        return plan;
    }

    private static void copyFirst(Map<String, Object> plan, String from, String to) {
        Object v = plan.get(from);
        if (v == null || String.valueOf(v).isBlank()) {
            v = plan.get(to);
        }
        if (v != null && !String.valueOf(v).isBlank()) {
            plan.put(to, v);
        }
    }

    static Integer asInt(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof Number n) {
            return n.intValue();
        }
        try {
            return Integer.valueOf(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String leakAuditStateText(Integer isSubmit) {
        if (isSubmit == null) {
            return "未提交";
        }
        return switch (isSubmit) {
            case 1 -> "草稿，需提交并审批通过";
            case 2 -> "待审批，需审批通过";
            case 4 -> "审核未通过，需重新提交并审批通过";
            default -> "审核状态未知（Is_Submit=" + isSubmit + "）";
        };
    }

    @RequestMapping(value = {"/leak/go2AddLeakPlan", "/leak/go2AddLeakPlan.do",
            "/leak/go2AddLeakPlan.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2AddLeakPlan(@RequestParam Map<String, String> form,
                                              HttpServletRequest request) {
        String incoming = trimToNull(form.get("leakPlanId"));
        final String leakPlanId = incoming == null ? UUID.randomUUID().toString() : incoming;
        final String uid = userId(request);
        final String opId = operationId(form);

        Map<String, Object> start = bpm.start(flowLeak, leakPlanId, uid, Map.of());
        if (!"success".equals(start.get("result"))) {
            return fail("添加测漏计划失败（流程未启动）：" + start.get("message"));
        }
        final String procInstId = str(start.get("processInstanceId"));

        Map<String, Object> plan = normalizeLeakCreateForm(form);
        plan.put("leakPlanId", leakPlanId);
        try {
            inTransaction(() -> {
                if (query.insertLeakPlan(plan) <= 0) {
                    throw new BusinessWriteException("测漏计划写入影响 0 行");
                }
                query.updateLeakPlanFlow(leakPlanId, 1, "已申请", 0, procInstId);
            });
        } catch (RuntimeException e) {
            return compensate("add", opId, leakPlanId, null, null, procInstId,
                    "添加测漏计划失败", rootMessage(e), uid, true);
        }
        return success("添加测漏计划信息成功！");
    }

    @RequestMapping(value = {"/leak/go2SubmitLeakPlan", "/leak/go2SubmitLeakPlan.do",
            "/leak/go2SubmitLeakPlan.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2SubmitLeakPlan(@RequestParam Map<String, String> form,
                                                 HttpServletRequest request) {
        List<Map<String, Object>> items = parseArray(form.get("leakPlanIdTaskIdJson"));
        if (items.isEmpty()) {
            return fail("业务操作失败！");
        }
        String uid = userId(request);
        String opId = operationId(form);
        for (Map<String, Object> it : items) {
            String planId = str(it.get("leakPlanId"));
            String taskId = str(it.get("taskId"));
            if (planId == null || taskId == null) {
                return fail("业务操作失败！");
            }

            String procInstId = query.resolveProcessInstanceId(taskId);
            Map<String, Object> r = bpm.complete(taskId, uid, Map.of("leakAction", "2"));
            if (!"success".equals(r.get("result"))) {
                return fail("提交失败（流程未推进）：" + r.get("message"));
            }
            try {
                inTransaction(() -> {
                    if (query.updateLeakPlanFlow(planId, 2, "已提交", null, null) <= 0) {
                        throw new BusinessWriteException("计划不存在：" + planId);
                    }
                });
            } catch (RuntimeException e) {
                return compensate("submit", opId, planId, null, taskId, procInstId,
                        "提交失败", rootMessage(e), uid, true);
            }
        }
        return success("提交测漏计划信息成功！");
    }

    @RequestMapping(value = {"/leak/go2deleteLeakPlan", "/leak/go2deleteLeakPlan.do",
            "/leak/go2deleteLeakPlan.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2deleteLeakPlan(@RequestParam Map<String, String> form,
                                                 HttpServletRequest request) {
        List<Map<String, Object>> items = parseArray(form.get("leakPlanIdTaskIdJson"));
        if (items.isEmpty()) {
            return fail("业务操作失败！");
        }
        String uid = userId(request);
        String opId = operationId(form);
        for (Map<String, Object> it : items) {
            String planId = str(it.get("leakPlanId"));
            String taskId = str(it.get("taskId"));
            if (planId == null || taskId == null) {
                return fail("业务操作失败！");
            }

            Map<String, Object> r = bpm.complete(taskId, uid, Map.of("leakAction", "-1"));
            if (!"success".equals(r.get("result"))) {
                return fail("删除失败（流程未结束）：" + r.get("message"));
            }
            try {
                inTransaction(() -> {
                    if (query.deleteLeakPlan(planId) <= 0) {
                        throw new BusinessWriteException("计划不存在：" + planId);
                    }
                });
            } catch (RuntimeException e) {

                String reason = rootMessage(e);
                boolean recorded = recordCompensation("delete", opId, planId, null, taskId, null,
                        reason, uid);
                return fail("删除失败（业务写入失败，流程已按 leakAction=-1 正常结束，"
                        + "计划行仍在库中需人工清理；"
                        + (recorded ? "已记补偿待重放" : "补偿记录写入失败")
                        + "）：" + reason);
            }
        }
        return success("删除测漏计划信息成功！");
    }

    @RequestMapping(value = {"/leak/go2generateLeakTask", "/leak/go2generateLeakTask.do",
            "/leak/go2generateLeakTask.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2generateLeakTask(@RequestParam Map<String, String> form,
                                                   HttpServletRequest request) {
        String leakPlanId = trimToNull(form.get("leakPlanId"));
        String taskId = trimToNull(form.get("taskId"));
        if (leakPlanId == null) {
            return fail("业务操作失败！");
        }

        Map<String, Object> plan = query.selectLeakPlanDetail(leakPlanId);
        if (plan == null) {
            return fail("业务操作失败！计划不存在：" + leakPlanId);
        }

        if (Integer.valueOf(2).equals(asInt(plan.get("generateTaskStatus")))) {
            return fail("该计划已生成任务单，请勿重复生成");
        }

        Integer auditState = asInt(plan.get("isSubmit"));
        if (!Integer.valueOf(3).equals(auditState)) {
            return fail("该计划尚未审核通过（" + leakAuditStateText(auditState)
                    + "），不能生成任务单");
        }
        Object conditionRaw = plan.get("dealCondition");
        String condition = conditionRaw == null ? null : String.valueOf(conditionRaw).trim();
        if (!"已审批".equals(condition)) {
            return fail("该计划执行情况为「" + (condition == null || condition.isEmpty() ? "空" : condition)
                    + "」，需为「已审批」才能生成任务单");
        }
        String uid = userId(request);
        String opId = operationId(form);
        final String leakTaskId = UUID.randomUUID().toString();
        final String procInstId = taskId == null ? null : query.resolveProcessInstanceId(taskId);

        if (taskId != null) {
            Map<String, Object> vars = new HashMap<>();
            vars.put("leakTaskId", leakTaskId);
            vars.put("taskStatus", 0);
            Map<String, Object> r = bpm.complete(taskId, uid, vars);
            if (!"success".equals(r.get("result"))) {
                return fail("生成任务单失败（流程未推进）：" + r.get("message"));
            }
        }
        try {
            inTransaction(() -> {

                if (query.insertLeakTask(leakTaskId, leakPlanId, 0, query.taskStatusValue("0")) <= 0) {
                    throw new BusinessWriteException("任务单写入影响 0 行");
                }
                query.updateLeakPlanFlow(leakPlanId, null, null, 2, null);
            });
        } catch (RuntimeException e) {
            return compensate("generateTask", opId, leakPlanId, leakTaskId, taskId, procInstId,
                    "生成任务单失败", rootMessage(e), uid, taskId != null);
        }
        return success("生成测漏任务单成功！");
    }

    @RequestMapping(value = {"/leak/go2ApprovalLeakPlan", "/leak/go2ApprovalLeakPlan.do",
            "/leak/go2ApprovalLeakPlan.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2ApprovalLeakPlan(@RequestParam Map<String, String> form,
                                                   HttpServletRequest request) {
        List<Map<String, Object>> items = parseArray(form.get("leakPlanIdTaskIdJson"));
        if (items.isEmpty()) {
            return fail("业务操作失败！");
        }
        String isSubmit = trimToNull(form.get("isSubmit"));
        if (isSubmit == null) {
            return fail("业务操作失败！审批状态为空");
        }
        int status;
        try {
            status = Integer.parseInt(isSubmit);
        } catch (NumberFormatException e) {
            return fail("业务操作失败！审批状态非法：" + isSubmit);
        }
        String uid = userId(request);
        String opId = operationId(form);
        for (Map<String, Object> it : items) {
            String planId = str(it.get("leakPlanId"));
            String taskId = str(it.get("taskId"));
            if (planId == null || taskId == null) {
                return fail("业务操作失败！");
            }
            String procInstId = query.resolveProcessInstanceId(taskId);
            Map<String, Object> r = bpm.complete(taskId, uid, Map.of("isSubmit", isSubmit));
            if (!"success".equals(r.get("result"))) {
                return fail("审批失败（流程未推进）：" + r.get("message"));
            }
            try {
                inTransaction(() -> {
                    if (query.updateLeakPlanApproval(planId, status, form.get("approveReason")) <= 0) {
                        throw new BusinessWriteException("计划不存在：" + planId);
                    }
                });
            } catch (RuntimeException e) {
                return compensate("approve", opId, planId, null, taskId, procInstId,
                        "审批失败", rootMessage(e), uid, true);
            }
        }
        return success("审批测漏计划信息成功！");
    }

    @RequestMapping(value = {"/leak/go2LeakTaskAllot", "/leak/go2LeakTaskAllot.do",
            "/leak/go2LeakTaskAllot.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2LeakTaskAllot(@RequestParam Map<String, String> form,
                                                HttpServletRequest request) {
        List<Map<String, Object>> items = parseArray(form.get("leakPlanIdleakTaskIdGzlTaskIdJson"));
        if (items.isEmpty()) {
            return fail("业务操作失败！");
        }
        String leakManId = trimToNull(form.get("leakManId"));
        if (leakManId == null) {
            return fail("业务操作失败！测漏人员为空");
        }
        String uid = userId(request);
        String opId = operationId(form);
        for (Map<String, Object> it : items) {
            String leakTaskId = str(it.get("leakTaskId"));
            String planId = str(it.get("leakPlanId"));
            String taskId = str(it.get("taskId") != null ? it.get("taskId") : it.get("gzlTaskId"));
            if (leakTaskId == null) {
                return fail("业务操作失败！任务单为空");
            }
            String procInstId = taskId == null ? null : query.resolveProcessInstanceId(taskId);
            if (taskId != null) {
                Map<String, Object> vars = new HashMap<>();
                vars.put("leakManIdList", leakManId);
                vars.put("taskStatus", 2);
                Map<String, Object> r = bpm.complete(taskId, uid, vars);
                if (!"success".equals(r.get("result"))) {
                    return fail("派单失败（流程未推进）：" + r.get("message"));
                }
            }
            try {
                inTransaction(() -> {

                    if (query.assignLeakTask(leakTaskId, leakManId, query.taskStatusValue("1")) <= 0) {
                        throw new BusinessWriteException("任务单不存在：" + leakTaskId);
                    }

                    if (planId != null) {
                        query.updateLeakPlanFlow(planId, null, "已执行", null, null);
                    }
                });
            } catch (RuntimeException e) {
                return compensate("allot", opId, null, leakTaskId, taskId, procInstId,
                        "派工失败", rootMessage(e), uid, taskId != null);
            }
        }
        return success("分配测漏任务成功！");
    }

    @RequestMapping(value = {"/leak/report/events", "/leak/report/events.do",
            "/leak/report/events.mvc"}, method = RequestMethod.GET)
    public Map<String, Object> leakReportEvents(@RequestParam Map<String, String> q) {
        int pageNo = intOrDefault(q.get("pageNo"), 1);
        int pageSize = intOrDefault(q.get("pageSize"), 20);
        LeakQueryPort.ReportPage page = query.selectLeakReportEvents(
                trimToNull(q.get("userId")), trimToNull(q.get("planMonth")), pageNo, pageSize);
        return reportEnvelope(page);
    }

    @RequestMapping(value = {"/leak/report/export", "/leak/report/export.do",
            "/leak/report/export.mvc"}, method = RequestMethod.GET)
    public org.springframework.http.ResponseEntity<byte[]> leakReportExport(
            @RequestParam Map<String, String> q) {
        List<Map<String, Object>> rows = query.selectLeakReportExportRows(
                trimToNull(q.get("deptId")), trimToNull(q.get("userId")),
                trimToNull(q.get("planMonth")));
        byte[] body = com.l3water.leak.report.XlsxWriter.leakReport("测漏报表统计", rows);

        String ascii = "leak-report.xlsx";
        String cn = "测漏报表统计.xlsx";
        String encoded;
        try {
            encoded = java.net.URLEncoder.encode(cn, java.nio.charset.StandardCharsets.UTF_8)
                    .replace("+", "%20");
        } catch (Exception e) {
            encoded = ascii;
        }
        return org.springframework.http.ResponseEntity.ok()
                .header("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .header("Content-Disposition",
                        "attachment; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded)
                .body(body);
    }

    private static String operationId(Map<String, String> form) {
        String s = trimToNull(form == null ? null : form.get("operationId"));
        return s != null ? s : UUID.randomUUID().toString();
    }

    private void inTransaction(Runnable body) {
        if (tx == null) {
            body.run();
            return;
        }
        tx.executeWithoutResult(status -> body.run());
    }

    private Map<String, String> compensate(String operation, String operationId, String leakPlanId,
                                           String leakTaskId, String flowTaskId, String procInstId,
                                           String prefix, String reason, String uid,
                                           boolean flowAdvanced) {
        if (!flowAdvanced) {
            return fail(prefix + "（业务写入失败，流程未推进）：" + reason);
        }
        if (procInstId == null || procInstId.isBlank()) {
            recordCompensation(operation, operationId, leakPlanId, leakTaskId, flowTaskId, null,
                    reason, uid);
            return fail(prefix + "（业务写入失败，流程已推进但取不到流程实例号，已记补偿待人工处理）："
                    + reason);
        }
        Map<String, Object> t = bpm.terminate(procInstId);
        if (t != null && "success".equals(t.get("result"))) {
            return fail(prefix + "（业务写入失败，流程已回滚）：" + reason);
        }
        String why = t == null ? "无响应" : String.valueOf(t.get("message"));
        boolean recorded = recordCompensation(operation, operationId, leakPlanId, leakTaskId,
                flowTaskId, procInstId, reason + " / terminate=" + why, uid);
        return fail(prefix + "（业务写入失败，流程回滚未成功，"
                + (recorded ? "已记补偿待重放" : "补偿记录写入也失败，需人工介入")
                + "）：" + reason);
    }

    private boolean recordCompensation(String operation, String operationId, String leakPlanId,
                                       String leakTaskId, String flowTaskId, String procInstId,
                                       String reason, String uid) {
        try {
            query.insertCompensation(new LeakQueryPort.CompensationRecord(
                    UUID.randomUUID().toString(), operationId, operation,
                    leakPlanId, leakTaskId, flowTaskId, procInstId, "pending", reason, uid));
            return true;
        } catch (DuplicateKeyException dup) {
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        String m = t.getMessage();
        return m == null || m.isBlank() ? t.getClass().getSimpleName() : m;
    }

    private static int intOrDefault(String raw, int dflt) {
        String s = trimToNull(raw);
        if (s == null) {
            return dflt;
        }
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return dflt;
        }
    }

    private static Map<String, Object> reportEnvelope(LeakQueryPort.ReportPage page) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", page.dataList());
        data.put("pageNo", page.pageNo());
        data.put("pageSize", page.pageSize());
        data.put("total", page.total());
        data.put("pages", page.pages());
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", 0);
        r.put("msg", "success");
        r.put("data", data);
        return r;
    }

    private static class BusinessWriteException extends RuntimeException {
        BusinessWriteException(String message) {
            super(message);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> parseArray(String raw) {
        if (raw == null || raw.isBlank() || "[]".equals(raw.trim())) {
            return List.of();
        }
        try {
            List<Map<String, Object>> l = json.readValue(raw, List.class);
            return l == null ? List.of() : l;
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String userId(HttpServletRequest request) {
        Object u = request == null ? null : request.getAttribute("l3.user");
        return u == null ? "system" : String.valueOf(u);
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static Map<String, String> success(String message) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("result", "success");
        m.put("message", message);
        return m;
    }

    private static Map<String, String> fail(String message) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("result", "fail");
        m.put("message", message);
        return m;
    }

    private static Map<String, Object> route(String path, String id, String params, String status) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("path", path);
        m.put("id", id);
        m.put("params", params);
        m.put("status", status);
        return m;
    }

    private static final List<Map<String, Object>> ROUTES = List.of(
            route("/leak/leakstate.do", "leak.leakstate", "leaktime(yyyy-MM 或更细),username", "verified"),
            route("/leak/getLeakPlanDetailByLeakPlanId.do", "leak.getLeakPlanDetailByLeakPlanId", "leakPlanId", "verified"),
            route("/leak/go2UpdateLeakPlan.do", "leak.go2UpdateLeakPlan", "leakPlanId+表单字段(POST)", "verified"),
            route("/leak/getUserListByDeptId.do", "leak.getUserListByDeptId", "deptId(POST)", "verified"),
            route("/leak/getLeakManGroupMemberByGroupId.do", "leak.getLeakManGroupMemberByGroupId", "groupId(POST)", "verified"),
            route("/leak/getJudgmentWorkFlowTaskId.do", "leak.getJudgmentWorkFlowTaskId", "taskId(POST)，引擎任务表只读判定", "verified"),
            route("/leak/getBatchJudgmentWorkFlowTaskId.do", "leak.getBatchJudgmentWorkFlowTaskId", "taskIdsStr(POST，逗号分隔)", "verified"),
            route("/leak/go2LeakMobileTask.do", "leak.go2LeakMobileTask", "operating,leakTaskId,leakPlanId,taskId,taskStatus,...(POST)", "verified: submit/finish 均真写"),
            route("/leak/go2AddLeakPlan.do", "leak.go2AddLeakPlan", "LeakPlan 表单(POST)", "bpm-adapter(8186)"),
            route("/leak/go2SubmitLeakPlan.do", "leak.go2SubmitLeakPlan", "leakPlanIdTaskIdJson(POST)", "bpm-adapter(8186)"),
            route("/leak/go2deleteLeakPlan.do", "leak.go2deleteLeakPlan", "leakPlanIdTaskIdJson(POST)", "bpm-adapter(8186)"),
            route("/leak/go2generateLeakTask.do", "leak.go2generateLeakTask", "leakPlanId,taskId(POST)", "bpm-adapter(8186)"),
            route("/leak/go2ApprovalLeakPlan.do", "leak.go2ApprovalLeakPlan", "leakPlanIdTaskIdJson,isSubmit,approveReason(POST)", "bpm-adapter(8186)"),
            route("/leak/go2LeakTaskAllot.do", "leak.go2LeakTaskAllot", "leakPlanIdleakTaskIdGzlTaskIdJson,leakManId(POST)", "bpm-adapter(8186)"),

            route("/leak/report.do", "leak.report", "分页参数(GET)，见契约 leak.report", "verified"),

            route("/leak/plans", "leak.plans", "planMonth,deptId,userId,status,keyword,planMan,pageNo,pageSize(GET)", "verified/L1"),
            route("/leak/plans/{id}/timeline", "leak.planTimeline", "id(路径参数)，按 Process_ID 查流程任务历史(GET)", "verified/L1"),

            route("/leak/plans/{id}/tasks", "leak.planTasks", "id(路径参数)，按 Leak_Plan_ID 查 leaktask 13 列(GET)", "verified/L2"),

            route("/leak/report/events", "leak.reportEvents", "userId,planMonth,pageNo,pageSize(GET)，按人+月份", "verified/L3"),
            route("/leak/report/export", "leak.reportExport", "deptId,userId,planMonth(GET)，返回 xlsx 二进制流（Bearer）", "verified/L3"),

            route("/leak/tasks", "leak.tasks", "leakMan,planMonth,taskStatus,isSend,pageNo,pageSize(GET)", "verified/任务管理"),
            route("/leak/groups", "leak.groups", "无参(GET)，sys_group GROUPTYPE=jishuban（2026-11-23 由 celouzu 改）", "verified/任务管理"));

    @RequestMapping({"/leak/_routes", "/leak/_routes.do", "/leak/_routes.mvc"})
    public Map<String, Object> routes() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", "leak-service");
        data.put("routeCount", ROUTES.size());
        data.put("wire", "裸数组/裸对象/直写文本/result-message 双形态并存（照老系统），包络仅用于 401 与本表");
        data.put("routes", new ArrayList<>(ROUTES));
        return CodeEnvelope.success(data).toMap();
    }

    @RequestMapping({"/leak/report", "/leak/report.do", "/leak/report.mvc"})
    public Map<String, Object> leakReport(@RequestParam(value = "deptId", required = false) String deptId,
                                          @RequestParam(value = "userId", required = false) String userId,
                                          @RequestParam(value = "planMonth", required = false) String planMonth,
                                          @RequestParam(value = "pageNo", defaultValue = "1") int pageNo,
                                          @RequestParam(value = "pageSize", defaultValue = "20") int pageSize) {
        try {
            LeakQueryPort.ReportPage page = query.selectLeakReport(deptId, userId, planMonth, pageNo, pageSize);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("dataList", page.dataList());
            data.put("pageNo", page.pageNo());
            data.put("pageSize", page.pageSize());
            data.put("total", page.total());
            data.put("pages", page.pages());
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("code", 0);
            r.put("msg", "success");
            r.put("data", data);
            return r;
        } catch (Exception e) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("dataList", List.of());
            data.put("pageNo", pageNo < 1 ? 1 : pageNo);
            data.put("pageSize", pageSize < 1 ? 20 : pageSize);
            data.put("total", 0L);
            data.put("pages", 0);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("code", 1);
            r.put("msg", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            r.put("data", data);
            return r;
        }
    }

    @RequestMapping({"/leak/plans", "/leak/plans.do", "/leak/plans.mvc"})
    public Map<String, Object> leakPlans(
            @RequestParam(value = "planMonth", required = false) String planMonth,
            @RequestParam(value = "deptId", required = false) String deptId,
            @RequestParam(value = "userId", required = false) String userId,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "planMan", required = false) String planMan,
            @RequestParam(value = "pageNo", defaultValue = "1") int pageNo,
            @RequestParam(value = "pageSize", defaultValue = "20") int pageSize) {
        try {
            LeakQueryPort.PlanPage page = query.selectLeakPlans(
                    planMonth, deptId, userId, status, keyword, planMan, pageNo, pageSize);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("dataList", page.dataList());
            data.put("pageNo", page.pageNo());
            data.put("pageSize", page.pageSize());
            data.put("total", page.total());
            data.put("pages", page.pages());
            return ok(data);
        } catch (Exception e) {
            return fail(e, emptyPage(pageNo, pageSize));
        }
    }

    @RequestMapping({"/leak/plans/{id}/timeline", "/leak/plans/{id}/timeline.do",
            "/leak/plans/{id}/timeline.mvc"})
    public Map<String, Object> leakPlanTimeline(@PathVariable("id") String id) {
        try {
            LeakQueryPort.PlanTimeline timeline = query.selectLeakPlanTimeline(id);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("leakPlanId", timeline.leakPlanId());
            data.put("processId", timeline.processId());
            data.put("nodes", timeline.nodes());
            return ok(data);
        } catch (Exception e) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("leakPlanId", id);
            data.put("processId", null);
            data.put("nodes", List.of());
            return fail(e, data);
        }
    }

    @RequestMapping({"/leak/plans/{id}/tasks", "/leak/plans/{id}/tasks.do",
            "/leak/plans/{id}/tasks.mvc"})
    public Map<String, Object> leakPlanTasks(@PathVariable("id") String id) {
        try {
            LeakQueryPort.PlanTasks tasks = query.selectLeakPlanTasks(id);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("leakPlanId", tasks.leakPlanId());
            data.put("dataList", tasks.dataList());
            return ok(data);
        } catch (Exception e) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("leakPlanId", id);
            data.put("dataList", List.of());
            return fail(e, data);
        }
    }

    @RequestMapping({"/leak/tasks", "/leak/tasks.do", "/leak/tasks.mvc"})
    public Map<String, Object> leakTasks(
            @RequestParam(value = "leakMan", required = false) String leakMan,
            @RequestParam(value = "planMonth", required = false) String planMonth,
            @RequestParam(value = "taskStatus", required = false) String taskStatus,
            @RequestParam(value = "isSend", required = false) String isSend,
            @RequestParam(value = "pageNo", defaultValue = "1") int pageNo,

            @RequestParam(value = "pageSize", defaultValue = "10") int pageSize) {
        try {
            LeakQueryPort.TaskPage page = query.selectLeakTasks(
                    trimToNull(leakMan), asInt(trimToNull(planMonth)),
                    trimToNull(taskStatus), asInt(trimToNull(isSend)), pageNo, pageSize);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("dataList", page.dataList());
            data.put("pageNo", page.pageNo());
            data.put("pageSize", page.pageSize());
            data.put("total", page.total());
            data.put("pages", page.pages());
            return ok(data);
        } catch (Exception e) {
            return fail(e, emptyPage(pageNo, pageSize));
        }
    }

    private static Map<String, Object> ok(Map<String, Object> data) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", 0);
        r.put("msg", "success");
        r.put("data", data);
        return r;
    }

    private static Map<String, Object> fail(Exception e, Map<String, Object> data) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", 1);
        r.put("msg", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        r.put("data", data);
        return r;
    }

    private static Map<String, Object> emptyPage(int pageNo, int pageSize) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", List.of());
        data.put("pageNo", pageNo < 1 ? 1 : pageNo);
        data.put("pageSize", pageSize < 1 ? 20 : pageSize);
        data.put("total", 0L);
        data.put("pages", 0);
        return data;
    }
}
