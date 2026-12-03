package com.l3water.routing.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.l3water.routing.bpm.BpmClient;
import com.l3water.routing.query.RoutingQueryPort;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RoutingController {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final RoutingQueryPort query;
    private final BpmClient bpm;

    private final TransactionTemplate tx;

    @Value("${l3.flow.routing:223c2027-5f6a-42a1-aa95-656e4d88f62f}")
    private String flowRouting;

    @Autowired
    public RoutingController(RoutingQueryPort query, BpmClient bpm,
                             ObjectProvider<PlatformTransactionManager> txManager) {
        this.query = query;
        this.bpm = bpm;
        PlatformTransactionManager m = txManager.getIfAvailable();
        this.tx = m == null ? null : new TransactionTemplate(m);
    }

    @RequestMapping({"/routing/getRoutingPlanDetailByPlanId",
            "/routing/getRoutingPlanDetailByPlanId.do", "/routing/getRoutingPlanDetailByPlanId.mvc"})
    public Map<String, Object> routingPlanDetail(@RequestParam("routingPlanId") String routingPlanId) {
        return query.selectRoutingPlanDetail(routingPlanId);
    }

    @RequestMapping(value = {"/routing/go2UpdateRoutingPlan", "/routing/go2UpdateRoutingPlan.do",
            "/routing/go2UpdateRoutingPlan.mvc"}, method = RequestMethod.POST)
    public String go2UpdateRoutingPlan(@RequestParam Map<String, String> form,
                                       HttpServletRequest request) {
        if (!canPlanWrite(userId(request))) {
            return "无权限：仅稽查室主任助理可修改巡检计划";
        }
        String routingPlanId = form.get("routingPlanId");
        if (routingPlanId == null || routingPlanId.isBlank()) {
            return "修改失败";
        }
        Map<String, Object> payload = new LinkedHashMap<>(form);
        return query.updateRoutingPlanForm(routingPlanId, payload) > 0 ? "修改成功" : "修改失败";
    }

    @RequestMapping(value = {"/routing/getUserListByDeptId", "/routing/getUserListByDeptId.do",
            "/routing/getUserListByDeptId.mvc"}, method = RequestMethod.POST)
    public List<Map<String, Object>> getUserListByDeptId(@RequestParam("deptId") String deptId) {
        return query.selectUsersByDeptId(deptId);
    }

    @RequestMapping(value = {"/routing/getRoutingManGroupMemberByGroupId",
            "/routing/getRoutingManGroupMemberByGroupId.do",
            "/routing/getRoutingManGroupMemberByGroupId.mvc"}, method = RequestMethod.POST)
    public List<Map<String, Object>> getRoutingManGroupMemberByGroupId(
            @RequestParam("groupId") String groupId) {
        return query.selectUsersByGroupId(groupId);
    }

    @RequestMapping(value = {"/routing/getRoutingMans", "/routing/getRoutingMans.do",
            "/routing/getRoutingMans.mvc"}, method = RequestMethod.POST)
    public List<Map<String, Object>> getRoutingMans() {
        List<Map<String, Object>> rows = query.selectRoutingMans();
        return rows == null ? new ArrayList<>() : rows;
    }

    @RequestMapping(value = {"/routing/getJudgmentWorkFlowTaskId",
            "/routing/getJudgmentWorkFlowTaskId.do", "/routing/getJudgmentWorkFlowTaskId.mvc"},
            method = RequestMethod.POST)
    public String getJudgmentWorkFlowTaskId(@RequestParam("taskId") String taskId) {
        try {
            return query.taskExists(taskId) ? "1" : "-1";
        } catch (RuntimeException e) {
            return "-1";
        }
    }

    @RequestMapping(value = {"/routing/getBatchJudgmentWorkFlowTaskId",
            "/routing/getBatchJudgmentWorkFlowTaskId.do",
            "/routing/getBatchJudgmentWorkFlowTaskId.mvc"}, method = RequestMethod.POST)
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

    @RequestMapping(value = {"/routing/getRoutingMansXy", "/routing/getRoutingMansXy.do",
            "/routing/getRoutingMansXy.mvc"}, method = RequestMethod.POST)
    public List<Map<String, Object>> getRoutingMansXy() {
        List<Map<String, Object>> rows = query.selectNewRoutingXys();
        return rows == null ? new ArrayList<>() : rows;
    }

    @RequestMapping(value = {"/routing/getRoutingHistXy", "/routing/getRoutingHistXy.do",
            "/routing/getRoutingHistXy.mvc"}, method = RequestMethod.POST)
    public List<Map<String, Object>> getRoutingHistXy(@RequestParam Map<String, String> form) {
        List<Map<String, Object>> rows = query.selectRoutingHistXys(
                form.get("userName"), form.get("taskId"),
                form.get("date_start"), form.get("date_end"));
        return rows == null ? new ArrayList<>() : rows;
    }

    @RequestMapping(value = {"/routing/saveRoutingXys", "/routing/saveRoutingXys.do",
            "/routing/saveRoutingXys.mvc"}, method = RequestMethod.POST)
    public Map<String, String> saveRoutingXys(@RequestParam Map<String, String> form) {
        String json = form.get("routingXys_Json");
        if (json == null || json.isBlank() || "[]".equals(json.trim())) {
            return fail("保存失败");
        }
        List<Map<String, Object>> xys;
        try {
            xys = MAPPER.readValue(json, List.class);
        } catch (Exception e) {
            return fail("保存失败");
        }
        if (xys == null || xys.isEmpty()) {
            return fail("保存失败");
        }

        int saved = query.insertRoutingXys(xys);
        return saved == xys.size() ? success("保存成功") : fail("保存失败");
    }

    @RequestMapping(value = {"/routing/signIn_routing", "/routing/signIn_routing.do",
            "/routing/signIn_routing.mvc"}, method = RequestMethod.POST)
    public Map<String, String> signInRouting(@RequestParam Map<String, String> form) {
        String mapScope = form.get("mapScope_Json");
        String planId = form.get("routingPlanID");
        if (mapScope == null || mapScope.isBlank() || "[]".equals(mapScope.trim())
                || "{}".equals(mapScope.trim()) || planId == null || planId.isBlank()) {
            return fail("签到失败");
        }
        return query.signInRoutingPlan(planId, mapScope) > 0 ? success("签到成功") : fail("签到失败");
    }

    @RequestMapping(value = {"/routing/saveRoutingLine", "/routing/saveRoutingLine.do",
            "/routing/saveRoutingLine.mvc"}, method = RequestMethod.POST)
    public Map<String, String> saveRoutingLine(@RequestParam Map<String, String> form) {
        String planId = form.get("routingPlanId");
        String routingLine = form.get("routingLine");
        String mapScope = form.get("mapScope_Json");
        if (planId == null || planId.isBlank() || mapScope == null || mapScope.isBlank()
                || "[]".equals(mapScope.trim()) || "{}".equals(mapScope.trim())) {
            return fail("保存路线失败");
        }
        return query.updateRoutingLineAndScope(planId, routingLine == null ? "" : routingLine, mapScope) > 0
                ? success("路线保存成功") : fail("保存路线失败");
    }

    @RequestMapping(value = {"/routing/updateAppRoutingTaskById", "/routing/updateAppRoutingTaskById.do",
            "/routing/updateAppRoutingTaskById.mvc"}, method = RequestMethod.POST)
    public Map<String, String> updateAppRoutingTaskById(@RequestParam Map<String, String> form,
                                                        HttpServletRequest request) {
        String operating = form.get("operating");
        String taskJson = form.get("routingTask_Json");
        if (operating == null || operating.isBlank()) {
            return fail("传入操作类型失败,请检查!");
        }
        if (taskJson == null || taskJson.isBlank() || "[]".equals(taskJson.trim())
                || "{}".equals(taskJson.trim())) {
            return fail("传入参数错误");
        }
        Map<String, Object> task;
        try {
            task = MAPPER.readValue(taskJson, Map.class);
        } catch (Exception e) {
            return fail("传入参数错误");
        }
        String routingTaskId = str(task.get("routingTaskId"));
        if (routingTaskId == null || routingTaskId.isBlank()) {
            return fail("传入参数RoutingTaskId为空");
        }
        int n;
        switch (operating) {
            case "submit" -> {

                n = query.updateRoutingTaskProgress(routingTaskId, "3",
                        str(task.get("finishRatie")), str(task.get("notFinishRatie")),
                        str(task.get("undoneReason")),
                        blankToNull(str(task.get("planBeginTime"))),
                        blankToNull(str(task.get("planEndTime"))));
            }
            case "start" -> n = query.updateRoutingTaskStartTime(routingTaskId);
            case "finish" -> {

                n = query.updateRoutingTaskFinish(routingTaskId,
                        str(task.get("finishRatie")), str(task.get("notFinishRatie")));
                if (n <= 0) {
                    return fail("保存失败");
                }
                String planId = str(task.get("routingPlanId"));
                if (planId == null) {
                    planId = query.selectPlanIdByTaskId(routingTaskId);
                }
                if (planId == null) {
                    return success("保存成功");
                }
                query.updateRoutingPlanFinish(planId);
                boolean allEnded = true;
                for (Map<String, Object> t : query.selectTasksByPlan(planId)) {
                    if (t.get("task_end_time") == null) {
                        allEnded = false;
                        break;
                    }
                }
                if (!allEnded) {
                    return success("保存成功");
                }
                Map<String, Object> flowTask = currentTask(planId);
                if (flowTask == null) {
                    return success("保存成功");
                }
                Map<String, Object> r = bpm.complete(str(flowTask.get("taskId")),
                        userId(request), Map.of());
                if (!"success".equals(r.get("result"))) {
                    return fail("结单失败（流程未推进）：" + r.get("message"));
                }
                return success("保存成功");
            }
            default -> {
                return fail("传入操作类型失败,请检查!");
            }
        }
        return n > 0 ? success("保存成功") : fail("保存失败");
    }

    private Map<String, Object> currentTask(String routingPlanId) {
        List<Map<String, Object>> tasks = bpm.taskList(null, routingPlanId, flowRouting);
        return tasks.isEmpty() ? null : tasks.get(0);
    }

    public static Map<String, Object> normalizePlanCreateForm(Map<String, String> form) {
        Map<String, Object> plan = new HashMap<>(form);
        copyFirst(plan, "planBeginTimeString", "planBeginTime");
        copyFirst(plan, "planEndTimeString", "planEndTime");
        copyFirst(plan, "planCreateTimeString", "planCreateTime");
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

    @RequestMapping(value = {"/routing/go2AddRoutingPlan", "/routing/go2AddRoutingPlan.do",
            "/routing/go2AddRoutingPlan.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2AddRoutingPlan(@RequestParam Map<String, String> form,
                                                 HttpServletRequest request) {
        String routingPlanId = trimToNull(form.get("routingPlanId"));
        if (routingPlanId == null) {
            routingPlanId = UUID.randomUUID().toString();
        }
        final String planId = routingPlanId;
        final String uid = userId(request);
        if (!canPlanWrite(uid)) {
            return fail("无权限：仅稽查室主任助理可新建巡检计划");
        }
        final String opId = operationId(form);
        Map<String, Object> plan = normalizePlanCreateForm(form);
        plan.put("routingPlanId", planId);

        try {
            inTransaction(() -> {

                if (query.insertRoutingPlan(plan) <= 0) {
                    throw new BusinessWriteException("计划写入影响 0 行");
                }
            });
        } catch (RuntimeException e) {
            return fail("添加巡检计划失败（业务写入失败，流程未启动）：" + rootMessage(e));
        }
        Map<String, Object> r = bpm.start(flowRouting, planId, uid, Map.of());
        if (!"success".equals(r.get("result"))) {

            boolean recorded = recordCompensation("add", opId, planId, "", null, null, null,
                    String.valueOf(r.get("message")), uid);
            return fail("添加巡检计划失败（计划已写入，流程未启动，"
                    + (recorded ? "已记补偿待重放" : "补偿记录写入失败，需人工介入")
                    + "）：" + r.get("message"));
        }
        final String procInstId = str(r.get("processInstanceId"));
        try {
            inTransaction(() -> query.updateRoutingPlanFlow(planId, null, null, null, procInstId));
        } catch (RuntimeException e) {

            boolean recorded = recordCompensation("add", opId, planId, "", null, procInstId, null,
                    "流程已启动但 Process_ID 回填失败：" + rootMessage(e), uid);
            return fail("添加巡检计划失败（流程已启动，实例号回填未完成，"
                    + (recorded ? "已记补偿待重放" : "补偿记录写入失败，需人工介入")
                    + "）：" + rootMessage(e));
        }
        return success("添加巡检计划信息成功！");
    }

    @RequestMapping(value = {"/routing/go2SubmitRoutingPlan", "/routing/go2SubmitRoutingPlan.do",
            "/routing/go2SubmitRoutingPlan.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2SubmitRoutingPlan(@RequestParam Map<String, String> form,
                                                    HttpServletRequest request) {
        List<Map<String, Object>> items = parseArray(form.get("routingPlanIdTaskIdJson"));
        if (items.isEmpty()) {
            return fail("业务操作失败！");
        }
        String uid = userId(request);
        if (!canPlanWrite(uid)) {
            return fail("无权限：仅稽查室主任助理可提交巡检计划");
        }
        String opId = operationId(form);
        for (Map<String, Object> it : items) {
            String planId = str(it.get("routingPlanId"));
            String taskId = str(it.get("taskId"));
            if (planId == null || taskId == null) {
                return fail("业务操作失败！");
            }

            Map<String, Object> current = query.selectRoutingPlanDetail(planId);
            if (current == null) {
                return fail("业务操作失败！计划不存在：" + planId);
            }
            Integer isSubmit = asInt(current.get("isSubmit"));
            if (isSubmit != null && isSubmit != 1 && isSubmit != 4) {
                return fail("当前计划状态不允许提交（Is_Submit=" + isSubmit + "，仅草稿/已驳回可提交）");
            }
            try {
                inTransaction(() -> {

                    if (query.updateRoutingPlanFlow(planId, 2, "已提交", null, null) <= 0) {
                        throw new BusinessWriteException("计划不存在：" + planId);
                    }
                });
            } catch (RuntimeException e) {
                return fail("提交失败（业务写入失败，流程未推进）：" + rootMessage(e));
            }
            Map<String, Object> r = bpm.complete(taskId, uid, Map.of("submit_flag", "2"));
            if (!"success".equals(r.get("result"))) {
                boolean recorded = recordCompensation("submit", opId, planId, "", taskId,
                        query.resolveProcessInstanceId(taskId), null,
                        String.valueOf(r.get("message")), uid);
                return fail("提交失败（计划已改为已提交，流程未推进，"
                        + (recorded ? "已记补偿待重放" : "补偿记录写入失败，需人工介入")
                        + "）：" + r.get("message"));
            }
        }
        return success("提交巡检计划信息成功！");
    }

    @RequestMapping(value = {"/routing/go2deleteRoutingPlan", "/routing/go2deleteRoutingPlan.do",
            "/routing/go2deleteRoutingPlan.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2deleteRoutingPlan(@RequestParam Map<String, String> form,
                                                    HttpServletRequest request) {
        List<Map<String, Object>> items = parseArray(form.get("routingPlanIdTaskIdJson"));
        if (items.isEmpty()) {
            return fail("业务操作失败！");
        }
        String uid = userId(request);
        if (!canPlanWrite(uid)) {
            return fail("无权限：仅稽查室主任助理可删除巡检计划");
        }
        String opId = operationId(form);
        for (Map<String, Object> it : items) {
            String planId = str(it.get("routingPlanId"));
            String taskId = str(it.get("taskId"));
            if (planId == null || taskId == null) {
                return fail("业务操作失败！");
            }

            Map<String, Object> current = query.selectRoutingPlanDetail(planId);
            if (current == null) {
                return fail("业务操作失败！计划不存在：" + planId);
            }
            Integer deleteIsSubmit = asInt(current.get("isSubmit"));
            if (deleteIsSubmit != null && deleteIsSubmit != 1 && deleteIsSubmit != 4) {
                return fail("当前计划状态不允许删除（Is_Submit=" + deleteIsSubmit
                        + "，仅草稿/已驳回可删除；待审批请先由审批人驳回）");
            }

            Map<String, Object> r = bpm.complete(taskId, uid, Map.of("submit_flag", "0"));
            if (!"success".equals(r.get("result"))) {
                return fail("删除失败（流程未结束）：" + r.get("message"));
            }
            try {
                inTransaction(() -> {
                    if (query.deleteRoutingPlan(planId) <= 0) {
                        throw new BusinessWriteException("计划不存在：" + planId);
                    }
                });
            } catch (RuntimeException e) {

                String reason = rootMessage(e);
                boolean recorded = recordCompensation("delete", opId, planId, "", taskId, null, null,
                        reason, uid);
                return fail("删除失败（流程已结束，计划行仍在库中需人工清理；"
                        + (recorded ? "已记补偿待人工处理" : "补偿记录写入失败，需人工介入")
                        + "）：" + reason);
            }
        }
        return success("删除巡检计划信息成功！");
    }

    @RequestMapping(value = {"/routing/go2generateRoutingTask", "/routing/go2generateRoutingTask.do",
            "/routing/go2generateRoutingTask.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2generateRoutingTask(@RequestParam Map<String, String> form,
                                                      HttpServletRequest request) {
        String routingPlanId = trimToNull(form.get("routingPlanId"));
        String taskId = trimToNull(form.get("taskId"));
        if (routingPlanId == null) {
            return fail("业务操作失败！");
        }
        final String uid = userId(request);
        if (!canPlanWrite(uid)) {
            return fail("无权限：仅稽查室主任助理可生成巡检任务单");
        }
        Map<String, Object> plan = query.selectRoutingPlanDetail(routingPlanId);
        if (plan == null) {
            return fail("业务操作失败！计划不存在：" + routingPlanId);
        }

        if (Integer.valueOf(2).equals(asInt(plan.get("generateTaskStatus")))) {
            return fail("该计划已生成任务单，请勿重复生成");
        }

        List<String> times = new ArrayList<>();
        String type = str(plan.get("routingType"));
        if ("R_3".equals(type)) {
            times.add("第一天");
            times.add("第二天");
            times.add("第三天");
        } else if ("R_5".equals(type)) {
            times.add("第一天");
            times.add("第二天");
            times.add("第三天");
            times.add("第四天");
            times.add("第五天");
        }

        if (times.isEmpty()) {
            return fail("巡检类型不支持生成任务单：" + (type == null || type.isBlank() ? "（空）" : type));
        }
        final String opId = operationId(form);

        try {
            inTransaction(() -> {
                for (String executeTime : times) {

                    if (query.insertRoutingTask(UUID.randomUUID().toString(), routingPlanId, 0, "0",
                            executeTime) <= 0) {
                        throw new BusinessWriteException("任务单写入影响 0 行：" + executeTime);
                    }
                }
                query.updateRoutingPlanFlow(routingPlanId, null, null, 2, null);
            });
        } catch (RuntimeException e) {
            return fail("生成任务单失败（业务写入失败已回滚，流程未推进）：" + rootMessage(e));
        }
        if (taskId != null) {

            Map<String, Object> r = bpm.complete(taskId, uid, Map.of());
            if (!"success".equals(r.get("result"))) {
                boolean recorded = recordCompensation("generateTask", opId, routingPlanId, "", taskId,
                        query.resolveProcessInstanceId(taskId), null,
                        String.valueOf(r.get("message")), uid);
                return fail("生成任务单失败（任务单已生成，流程未推进，"
                        + (recorded ? "已记补偿待重放" : "补偿记录写入失败，需人工介入")
                        + "）：" + r.get("message"));
            }
        }
        return success("生成巡检任务单成功！");
    }

    @RequestMapping(value = {"/routing/go2ApprovalRoutingPlan", "/routing/go2ApprovalRoutingPlan.do",
            "/routing/go2ApprovalRoutingPlan.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2ApprovalRoutingPlan(@RequestParam Map<String, String> form,
                                                      HttpServletRequest request) {
        List<Map<String, Object>> items = parseArray(form.get("routingPlanIdTaskIdJson"));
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

        int generateTaskStatus = status == 3 ? 1 : 0;
        String uid = userId(request);
        if (!canApprove(uid)) {
            return fail("无权限：仅稽查室主任可审批巡检计划");
        }
        String opId = operationId(form);

        String flowVars = "{\"isSubmit\":\"" + isSubmit + "\"}";
        for (Map<String, Object> it : items) {
            String planId = str(it.get("routingPlanId"));
            String taskId = str(it.get("taskId"));
            if (planId == null || taskId == null) {
                return fail("业务操作失败！");
            }
            try {
                inTransaction(() -> {
                    if (query.updateRoutingPlanApproval(planId, status, form.get("approveReason"),
                            generateTaskStatus) <= 0) {
                        throw new BusinessWriteException("计划不存在：" + planId);
                    }
                });
            } catch (RuntimeException e) {
                return fail("审批失败（业务写入失败，流程未推进）：" + rootMessage(e));
            }
            Map<String, Object> r = bpm.complete(taskId, uid, Map.of("isSubmit", isSubmit));
            if (!"success".equals(r.get("result"))) {
                boolean recorded = recordCompensation("approve", opId, planId, "", taskId,
                        query.resolveProcessInstanceId(taskId), flowVars,
                        String.valueOf(r.get("message")), uid);
                return fail("审批失败（审批结果已写入，流程未推进，"
                        + (recorded ? "已记补偿待重放" : "补偿记录写入失败，需人工介入")
                        + "）：" + r.get("message"));
            }
        }
        return success("审批巡检计划信息成功！");
    }

    @RequestMapping(value = {"/routing/go2RoutingTaskAssign", "/routing/go2RoutingTaskAssign.do",
            "/routing/go2RoutingTaskAssign.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2RoutingTaskAssign(@RequestParam Map<String, String> form,
                                                    HttpServletRequest request) {
        List<Map<String, Object>> items = parseArray(form.get("routingTaskIdAssignJson"));
        if (items.isEmpty()) {
            return fail("业务操作失败！");
        }
        String uid = userId(request);
        if (!canPlanWrite(uid)) {
            return fail("无权限：仅稽查室主任助理可分配巡检任务");
        }
        String routingMan = trimToNull(form.get("routingMan"));
        if (routingMan == null) {
            return fail("业务操作失败！巡检人员为空");
        }

        for (Map<String, Object> it : items) {
            String rid = str(it.get("routingTaskId"));
            if (rid != null && query.isRoutingTaskAssigned(rid)) {
                return fail("任务单已分配（已有巡检人），不能二次分配");
            }
        }
        String opId = operationId(form);
        for (Map<String, Object> it : items) {
            String routingTaskId = str(it.get("routingTaskId"));
            String planId = str(it.get("routingPlanId"));
            if (routingTaskId == null) {
                return fail("业务操作失败！任务单为空");
            }
            final String flowTaskId = str(it.get("taskId"));

            String resolvedFlowTaskId = flowTaskId;
            if ((resolvedFlowTaskId == null || resolvedFlowTaskId.isBlank()) && planId != null) {
                resolvedFlowTaskId = query.selectAssignFlowTaskId(planId);
            }

            boolean[] pushFlow = {false};
            try {
                inTransaction(() -> {

                    if (query.assignRoutingTask(routingTaskId, routingMan, createTaskCode(), "1") <= 0) {
                        throw new BusinessWriteException("任务单不存在：" + routingTaskId);
                    }
                    if (planId == null) {
                        return;
                    }
                    boolean allAssigned = true;
                    for (Map<String, Object> t : query.selectTasksByPlan(planId)) {
                        Object man = t.get("Routing_Man");
                        if (man == null || String.valueOf(man).isBlank()) {
                            allAssigned = false;
                            break;
                        }
                    }
                    if (!allAssigned) {
                        return;
                    }

                    query.updateRoutingPlanFlow(planId, null, "未执行", null, null);
                    pushFlow[0] = true;
                });
            } catch (RuntimeException e) {
                return fail("派单失败（业务写入失败已回滚，流程未推进）：" + rootMessage(e));
            }
            if (!pushFlow[0]) {
                continue;
            }
            if (resolvedFlowTaskId == null || resolvedFlowTaskId.isBlank()) {

                continue;
            }
            Map<String, Object> vars = new HashMap<>();
            vars.put("routingManIdList", List.of(uid));
            Map<String, Object> r = bpm.complete(resolvedFlowTaskId, uid, vars);
            if (!"success".equals(r.get("result"))) {
                boolean recorded = recordCompensation("assign", opId, planId, routingTaskId, resolvedFlowTaskId,
                        query.resolveProcessInstanceId(resolvedFlowTaskId), null,
                        String.valueOf(r.get("message")), uid);
                return fail("派单失败（任务已派发，流程未推进，"
                        + (recorded ? "已记补偿待重放" : "补偿记录写入失败，需人工介入")
                        + "）：" + r.get("message"));
            }
        }
        return success("分配巡检任务成功！");
    }

    @RequestMapping(value = {"/routing/getMobileTasks_xj", "/routing/getMobileTasks_xj.do",
            "/routing/getMobileTasks_xj.mvc"}, method = RequestMethod.POST)
    public Object getMobileTasksXj(@RequestParam(required = false) Map<String, String> form,
                                   HttpServletRequest request) {
        String userStr = trimToNull(form == null ? null : form.get("userStr"));
        String assignee = userStr != null ? userStr : userId(request);
        Map<String, Object> r = bpm.tasks(assignee, null, flowRouting);
        if (!"success".equals(r.get("result"))) {
            return fail("待办查询失败（bpm-adapter）：" + r.get("message"));
        }
        List<Map<String, Object>> out = new ArrayList<>();
        Object raw = r.get("tasks");
        if (raw instanceof List<?> tasks) {
            for (Object o : tasks) {
                if (!(o instanceof Map<?, ?> task)) {
                    continue;
                }
                String businessKey = str(task.get("businessKey"));
                Map<String, Object> detail = businessKey == null
                        ? null : query.selectMobileTaskDetail(businessKey);
                if (detail == null) {
                    continue;
                }
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("taskId", str(task.get("taskId")));
                m.put("tableName", "RoutingTask");
                m.put("detail", detail);
                out.add(m);
            }
        }
        return out;
    }

    @RequestMapping(value = {"/routing/report/day", "/routing/report/day.do",
            "/routing/report/day.mvc"}, method = RequestMethod.GET)
    public Map<String, Object> routingDayReport(
            @RequestParam(required = false) String routingMan,
            @RequestParam(required = false) String date) {
        if (date == null || date.isBlank()) {
            date = new java.text.SimpleDateFormat("yyyy-MM-dd").format(new java.util.Date());
        }
        List<Map<String, Object>> rows = query.selectRoutingDayReport(routingMan, date);
        List<Map<String, Object>> events = query.selectRoutingDayEvents(routingMan, date);
        List<Map<String, Object>> outRows = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("routingMan", r.get("Routing_Man"));
            row.put("userName", r.get("USERNAME"));
            row.put("realName", r.get("REALNAME"));
            row.put("deptName", r.get("DEPTNAME"));
            row.put("phone", r.get("PHONE"));
            row.put("routingDate", r.get("routing_date"));
            row.put("routingTime", r.get("time"));
            row.put("points", parsePolyline(str(r.get("map_Scope"))));
            outRows.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("rows", outRows);
        data.put("events", toEventList(events));
        return CodeEnvelope.success(data).toMap();
    }

    @RequestMapping(value = {"/routing/report/month", "/routing/report/month.do",
            "/routing/report/month.mvc"}, method = RequestMethod.GET)
    public Map<String, Object> routingMonthReport(
            @RequestParam(required = false) String routingMan,
            @RequestParam(required = false) String month) {
        if (month == null || month.isBlank()) {
            month = new java.text.SimpleDateFormat("yyyyMM").format(new java.util.Date());
        }
        List<Map<String, Object>> rows = query.selectRoutingMonthReport(routingMan, month);
        List<Map<String, Object>> events = query.selectRoutingMonthEvents(routingMan, month);
        List<Map<String, Object>> outRows = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("deptName", r.get("DEPTNAME"));
            row.put("routingMonth", r.get("ROUTING_MONTH"));

            row.put("areaNum", r.get("AREA_NUM"));
            row.put("taskNum", r.get("TASK_NUM"));
            outRows.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("rows", outRows);

        data.put("events", toEventList(events));
        return CodeEnvelope.success(data).toMap();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> parsePolyline(String scope) {
        List<Map<String, Object>> pts = new ArrayList<>();
        if (scope == null || scope.isBlank()) {
            return pts;
        }
        try {
            Map<String, Object> root = MAPPER.readValue(scope, Map.class);
            Object poly = root.get("polyline");
            if (poly instanceof List<?> list) {
                for (Object o : list) {
                    if (!(o instanceof Map<?, ?> p)) {
                        continue;
                    }
                    Map<String, Object> pt = new LinkedHashMap<>();
                    pt.put("x", p.get("x"));
                    pt.put("y", p.get("y"));
                    pt.put("hasSignIn", p.get("hasSignIn"));
                    pt.put("signInTime", p.get("signInTime"));
                    pts.add(pt);
                }
            }
        } catch (Exception e) {

        }
        return pts;
    }

    private List<Map<String, Object>> toEventList(List<Map<String, Object>> events) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (events == null) {
            return out;
        }
        for (Map<String, Object> e : events) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("reportTime", str(e.get("Report_Time")));
            m.put("eventAddr", str(e.get("Event_Addr")));
            m.put("eventDes", str(e.get("Event_Des")));
            out.add(m);
        }
        return out;
    }

    private static String createTaskCode() {
        String ts = new java.text.SimpleDateFormat("yyyyMMddHHmmss").format(new java.util.Date());
        int rnd = 100 + (int) (Math.random() * 900);
        return "XJ" + ts + rnd;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> parseArray(String raw) {
        if (raw == null || raw.isBlank() || "[]".equals(raw.trim())) {
            return List.of();
        }
        try {
            return MAPPER.readValue(raw, List.class);
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String userId(HttpServletRequest request) {
        Object u = request == null ? null : request.getAttribute("l3.user");
        return u == null ? "system" : String.valueOf(u);
    }

    private boolean hasAnyGroup(String uid, String... groupNames) {
        if (uid == null || uid.isBlank()) {
            return false;
        }
        List<String> groups = query.selectUserGroupNames(uid);
        for (String wanted : groupNames) {
            for (String g : groups) {
                if (g != null && g.trim().equals(wanted)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean canPlanWrite(String uid) {
        return hasAnyGroup(uid, "稽查室主任助理", "管理员");
    }

    private boolean canApprove(String uid) {
        return hasAnyGroup(uid, "稽查室主任", "管理员");
    }

    private boolean canViewRouting(String uid) {
        return hasAnyGroup(uid, "稽查室主任助理", "稽查室主任", "管理员");
    }

    private void inTransaction(Runnable body) {
        if (tx == null) {
            body.run();
            return;
        }
        tx.executeWithoutResult(status -> body.run());
    }

    private static String operationId(Map<String, String> form) {
        String s = trimToNull(form == null ? null : form.get("operationId"));
        return s != null ? s : UUID.randomUUID().toString();
    }

    private boolean recordCompensation(String operation, String operationId, String planId,
                                       String routingTaskId, String flowTaskId, String procInstId,
                                       String flowVars, String reason, String uid) {
        try {
            query.insertCompensation(new RoutingQueryPort.CompensationRecord(
                    UUID.randomUUID().toString(), operationId, operation,
                    planId, routingTaskId == null ? "" : routingTaskId,
                    flowTaskId, procInstId, flowVars, "pending", reason, uid));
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

    private static class BusinessWriteException extends RuntimeException {
        BusinessWriteException(String message) {
            super(message);
        }
    }

    private static String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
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
            route("/routing/getRoutingPlanDetailByPlanId.do", "routing.getRoutingPlanDetailByPlanId",
                    "routingPlanId", "verified"),
            route("/routing/go2UpdateRoutingPlan.do", "routing.go2UpdateRoutingPlan",
                    "routingPlanId+表单字段(POST)", "verified"),
            route("/routing/getUserListByDeptId.do", "routing.getUserListByDeptId", "deptId(POST)", "verified"),
            route("/routing/getRoutingManGroupMemberByGroupId.do", "routing.getRoutingManGroupMemberByGroupId",
                    "groupId(POST)", "verified"),
            route("/routing/getRoutingMans.do", "routing.getRoutingMans", "无（稽查班 jichaban 第一组，POST）", "verified"),
            route("/routing/getJudgmentWorkFlowTaskId.do", "routing.getJudgmentWorkFlowTaskId",
                    "taskId(POST)，引擎任务表只读判定", "verified"),
            route("/routing/getBatchJudgmentWorkFlowTaskId.do", "routing.getBatchJudgmentWorkFlowTaskId",
                    "taskIdsStr(POST，逗号分隔)", "verified"),
            route("/routing/getRoutingMansXy.do", "routing.getRoutingMansXy", "无（每人最新一条，POST）", "verified"),
            route("/routing/getRoutingHistXy.do", "routing.getRoutingHistXy",
                    "userName,taskId,date_start,date_end(均可选，POST)", "verified"),
            route("/routing/saveRoutingXys.do", "routing.saveRoutingXys",
                    "routingXys_Json(RoutingXy 数组 JSON 串，POST)", "verified"),
            route("/routing/signIn_routing.do", "routing.signIn_routing",
                    "mapScope_Json,routingPlanID(POST)", "verified"),
            route("/routing/updateAppRoutingTaskById.do", "routing.updateAppRoutingTaskById",
                    "routingTask_Json,operating=submit|start|finish(POST)", "verified"),
            route("/routing/go2AddRoutingPlan.do", "routing.go2AddRoutingPlan", "RoutingPlan 表单(POST)", "verified"),
            route("/routing/go2SubmitRoutingPlan.do", "routing.go2SubmitRoutingPlan", "routingPlanIdTaskIdJson(POST)", "verified"),
            route("/routing/go2deleteRoutingPlan.do", "routing.go2deleteRoutingPlan", "routingPlanIdTaskIdJson(POST)", "verified"),
            route("/routing/go2generateRoutingTask.do", "routing.go2generateRoutingTask", "routingPlanId,taskId(POST)", "verified"),
            route("/routing/go2ApprovalRoutingPlan.do", "routing.go2ApprovalRoutingPlan",
                    "routingPlanIdTaskIdJson,isSubmit,approveReason(POST)", "verified"),
            route("/routing/go2RoutingTaskAssign.do", "routing.go2RoutingTaskAssign",
                    "routingTaskIdAssignJson,routingMan(POST)", "verified"),
            route("/routing/getMobileTasks_xj.do", "routing.getMobileTasks_xj", "userStr(POST)", "verified"),
            route("/routing/report/day.do", "routing.getRoutingDayReport",
                    "routingMan(可选userId),date(yyyy-MM-dd,缺省=今天,GET)", "verified"),
            route("/routing/report/month.do", "routing.getRoutingMonthReport",
                    "routingMan(可选,视图无人员维度故忽略),month(yyyyMM,缺省=本月,GET)", "verified"),

            route("/routing/his-track.do", "routing.hisTrack",
                    "dateStart,dateEnd,deptId,routingMan,pageNo,pageSize(GET)", "verified/A3"),
            route("/routing/plans.do", "routing.plans",
                    "planMonth,deptId,routingMan,routingType,status,keyword,pageNo,pageSize(GET)", "verified/R1"),
            route("/routing/plans/{id}/timeline.do", "routing.planTimeline",
                    "id(路径参数)，按 Process_ID 查流程任务历史(GET)", "verified/R1"),
            route("/routing/plans/{id}/tasks.do", "routing.planTasks",
                    "id(路径参数)，按计划主键读 routingtask，不分页(GET)", "verified/R3"),
            route("/routing/tasks.do", "routing.tasks",
                    "status,routingMan,dateStart,dateEnd,routingPlanId,keyword,pageNo,pageSize(GET)",
                    "verified/R3"));

    @RequestMapping({"/routing/_routes", "/routing/_routes.do", "/routing/_routes.mvc"})
    public Map<String, Object> routes() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", "routing-service");
        data.put("routeCount", ROUTES.size());
        data.put("wire", "裸数组/裸对象/直写文本/result-message 四种形态并存（照老系统），包络仅用于 401 与本表");
        data.put("note", "巡检域无 state 表（leak 的 clstatus / equip 的 eqstatus 在巡检不存在），故没有 /routing/routingstate");
        data.put("routes", new ArrayList<>(ROUTES));
        return CodeEnvelope.success(data).toMap();
    }

    @RequestMapping({"/routing/his-track", "/routing/his-track.do", "/routing/his-track.mvc"})
    public Map<String, Object> hisTrack(@RequestParam(value = "dateStart", required = false) String dateStart,
                                        @RequestParam(value = "dateEnd", required = false) String dateEnd,
                                        @RequestParam(value = "deptId", required = false) String deptId,
                                        @RequestParam(value = "routingMan", required = false) String routingMan,
                                        @RequestParam(value = "pageNo", defaultValue = "1") int pageNo,
                                        @RequestParam(value = "pageSize", defaultValue = "20") int pageSize) {
        try {
            RoutingQueryPort.HisTrackPage page = query.selectHisTrack(
                    dateStart, dateEnd, deptId, routingMan, pageNo, pageSize);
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

    @RequestMapping({"/routing/plans", "/routing/plans.do", "/routing/plans.mvc"})
    public Map<String, Object> routingPlans(
            @RequestParam(value = "planMonth", required = false) String planMonth,
            @RequestParam(value = "deptId", required = false) String deptId,
            @RequestParam(value = "routingMan", required = false) String routingMan,
            @RequestParam(value = "routingType", required = false) String routingType,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "pageNo", defaultValue = "1") int pageNo,
            @RequestParam(value = "pageSize", defaultValue = "20") int pageSize,
            HttpServletRequest request) {

        String uid = userId(request);
        if (!canViewRouting(uid)) {
            return CodeEnvelope.failed(
                    "无权限：巡检计划仅稽查室主任助理/主任可见").toMap();
        }
        try {

            RoutingQueryPort.PlanPage page = query.selectRoutingPlans(
                    planMonth, deptId, routingMan, routingType, status, keyword, uid, pageNo, pageSize);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("dataList", page.dataList());
            data.put("pageNo", page.pageNo());
            data.put("pageSize", page.pageSize());
            data.put("total", page.total());
            data.put("pages", page.pages());
            data.put("summary", page.summary());
            return CodeEnvelope.success(data).toMap();
        } catch (Exception e) {

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("dataList", List.of());
            data.put("pageNo", pageNo < 1 ? 1 : pageNo);
            data.put("pageSize", pageSize < 1 ? 20 : pageSize);
            data.put("total", 0L);
            data.put("pages", 0);
            data.put("summary", Map.of("total", 0L, "draft", 0L, "pending", 0L,
                    "approved", 0L, "generated", 0L, "rejected", 0L));
            Map<String, Object> r = CodeEnvelope.failed(
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()).toMap();
            r.put("data", data);
            return r;
        }
    }

    @RequestMapping({"/routing/plans/{id}/timeline", "/routing/plans/{id}/timeline.do",
            "/routing/plans/{id}/timeline.mvc"})
    public Map<String, Object> routingPlanTimeline(
            @org.springframework.web.bind.annotation.PathVariable("id") String id) {
        try {
            RoutingQueryPort.PlanTimeline timeline = query.selectRoutingPlanTimeline(id);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("routingPlanId", timeline.routingPlanId());
            data.put("processId", timeline.processId());
            data.put("nodes", timeline.nodes());
            return CodeEnvelope.success(data).toMap();
        } catch (Exception e) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("routingPlanId", id);
            data.put("processId", null);
            data.put("nodes", List.of());
            Map<String, Object> r = CodeEnvelope.failed(
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()).toMap();
            r.put("data", data);
            return r;
        }
    }

    @RequestMapping({"/routing/plans/{id}/tasks", "/routing/plans/{id}/tasks.do",
            "/routing/plans/{id}/tasks.mvc"})
    public Map<String, Object> routingPlanTasks(
            @org.springframework.web.bind.annotation.PathVariable("id") String id) {
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("routingPlanId", id);
            data.put("dataList", query.selectRoutingTasksByPlan(id));
            return CodeEnvelope.success(data).toMap();
        } catch (Exception e) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("routingPlanId", id);
            data.put("dataList", List.of());
            Map<String, Object> r = CodeEnvelope.failed(
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()).toMap();
            r.put("data", data);
            return r;
        }
    }

    @RequestMapping({"/routing/tasks", "/routing/tasks.do", "/routing/tasks.mvc"})
    public Map<String, Object> routingTasks(
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "routingMan", required = false) String routingMan,
            @RequestParam(value = "dateStart", required = false) String dateStart,
            @RequestParam(value = "dateEnd", required = false) String dateEnd,
            @RequestParam(value = "routingPlanId", required = false) String routingPlanId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "pageNo", defaultValue = "1") int pageNo,
            @RequestParam(value = "pageSize", defaultValue = "20") int pageSize,
            HttpServletRequest request) {

        String uid = userId(request);
        if (!canViewRouting(uid)) {
            return CodeEnvelope.failed(
                    "无权限：巡检任务仅稽查室主任助理/主任可见").toMap();
        }
        try {

            RoutingQueryPort.TaskPage page = query.selectRoutingTasks(
                    status, routingMan, dateStart, dateEnd, routingPlanId, keyword, uid, pageNo, pageSize);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("dataList", page.dataList());
            data.put("pageNo", page.pageNo());
            data.put("pageSize", page.pageSize());
            data.put("total", page.total());
            data.put("pages", page.pages());
            data.put("summary", page.summary());
            return CodeEnvelope.success(data).toMap();
        } catch (Exception e) {

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("dataList", List.of());
            data.put("pageNo", pageNo < 1 ? 1 : pageNo);
            data.put("pageSize", pageSize < 1 ? 20 : pageSize);
            data.put("total", 0L);
            data.put("pages", 0);
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("total", 0L);
            empty.put("unassigned", 0L);
            empty.put("notStarted", 0L);
            empty.put("accepted", 0L);
            empty.put("executing", 0L);
            empty.put("done", 0L);
            empty.put("confirmed", 0L);
            empty.put("rejected", 0L);
            empty.put("unfinished", 0L);
            data.put("summary", empty);
            Map<String, Object> r = CodeEnvelope.failed(
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()).toMap();
            r.put("data", data);
            return r;
        }
    }
}
