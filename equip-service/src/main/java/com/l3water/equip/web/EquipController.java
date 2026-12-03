package com.l3water.equip.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.l3water.equip.bpm.BpmClient;
import com.l3water.equip.bpm.EquipTaskIndex;
import com.l3water.equip.query.EquipQueryPort;
import com.l3water.equip.report.XlsxWriter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class EquipController {

    private final EquipQueryPort query;
    private final BpmClient bpm;
    private final EquipTaskIndex taskIndex;
    private final ObjectMapper json = new ObjectMapper();

    @Value("${l3.flow.equip:ce055469-c330-4b8f-9aae-ba1e66b66fca}")
    private String flowEquip;

    @Autowired
    public EquipController(EquipQueryPort query, BpmClient bpm, EquipTaskIndex taskIndex) {
        this.query = query;
        this.bpm = bpm;
        this.taskIndex = taskIndex;
    }

    @RequestMapping({"/equip/equipstate", "/equip/equipstate.do", "/equip/equipstate.mvc"})
    public List<Map<String, Object>> equipstate(@RequestParam("equiptime") String equiptime,
                                               @RequestParam("username") String username) {
        String month = equiptime != null && equiptime.length() >= 7 ? equiptime.substring(0, 7) : "";
        List<Map<String, Object>> rows = query.selectEquipPipeStates(month, username);
        return rows == null ? new ArrayList<>() : rows;
    }

    @RequestMapping({"/equip/getEquipPlanDetailByEquipPlanId",
            "/equip/getEquipPlanDetailByEquipPlanId.do", "/equip/getEquipPlanDetailByEquipPlanId.mvc"})
    public Map<String, Object> equipPlanDetail(@RequestParam("equipPlanId") String equipPlanId) {
        return query.selectEquipPlanDetail(equipPlanId);
    }

    @RequestMapping(value = {"/equip/go2UpdateEquipPlan", "/equip/go2UpdateEquipPlan.do",
            "/equip/go2UpdateEquipPlan.mvc"}, method = RequestMethod.POST)
    public String go2UpdateEquipPlan(@RequestParam Map<String, String> form) {
        String equipPlanId = form.get("equipPlanId");
        if (equipPlanId == null || equipPlanId.isBlank()) {
            return "修改失败";
        }
        Map<String, Object> payload = new LinkedHashMap<>(form);
        return query.updateEquipPlanForm(equipPlanId, payload) > 0 ? "修改成功" : "修改失败";
    }

    @RequestMapping(value = {"/equip/getUserListByDeptId", "/equip/getUserListByDeptId.do",
            "/equip/getUserListByDeptId.mvc"}, method = RequestMethod.POST)
    public List<Map<String, Object>> getUserListByDeptId(@RequestParam("deptId") String deptId) {
        return query.selectUsersByDeptId(deptId);
    }

    @RequestMapping(value = {"/equip/getEquipManGroupMemberByGroupId",
            "/equip/getEquipManGroupMemberByGroupId.do", "/equip/getEquipManGroupMemberByGroupId.mvc"},
            method = RequestMethod.POST)
    public List<Map<String, Object>> getEquipManGroupMemberByGroupId(@RequestParam("groupId") String groupId) {
        return query.selectUsersByGroupId(groupId);
    }

    @RequestMapping(value = {"/equip/getJudgmentWorkFlowTaskId", "/equip/getJudgmentWorkFlowTaskId.do",
            "/equip/getJudgmentWorkFlowTaskId.mvc"}, method = RequestMethod.POST)
    public String getJudgmentWorkFlowTaskId(@RequestParam("taskId") String taskId) {
        try {
            return query.taskExists(taskId) ? "1" : "-1";
        } catch (RuntimeException e) {
            return "-1";
        }
    }

    @RequestMapping(value = {"/equip/getBatchJudgmentWorkFlowTaskId",
            "/equip/getBatchJudgmentWorkFlowTaskId.do", "/equip/getBatchJudgmentWorkFlowTaskId.mvc"},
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

    @RequestMapping(value = {"/equip/go2EquipMobileTask", "/equip/go2EquipMobileTask.do",
            "/equip/go2EquipMobileTask.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2EquipMobileTask(@RequestParam Map<String, String> form,
                                                  HttpServletRequest request) {
        String operating = form.get("operating");
        String equipTaskId = form.get("equipTaskId");
        String equipPlanId = form.get("equipPlanId");
        String taskId = form.get("taskId");
        String taskStatus = form.get("taskStatus");

        if (operating == null || operating.isBlank()) {
            return fail("操作测漏信息失败！传入参数错误");
        }
        if (equipTaskId == null || equipTaskId.isBlank()) {
            return fail("操作测漏信息失败！传入参数EquipTaskId为空！");
        }
        if (equipPlanId == null || equipPlanId.isBlank()) {
            return fail("操作测漏信息失败！传入参数EquipPlanId为空！");
        }
        if (taskId == null || taskId.isBlank()) {
            return fail("操作测漏信息失败！传入参数 TaskId为空 ！");
        }
        if ("submit".equals(operating)) {
            if (taskStatus == null || taskStatus.isBlank()) {
                return fail("操作测漏信息失败！传入参数 TaskStatus为空 ！");
            }

            String status = query.taskStatusValue("3");
            int n = query.updateEquipTaskProgress(equipTaskId, status,
                    form.get("finishRatie"), form.get("notFinishRatie"),
                    form.get("undoneReason"));
            return n > 0 ? success("提交测漏任务信息成功！")
                    : fail("操作测漏信息失败！任务不存在或状态未变化");
        }

        if ("finish".equals(operating)) {
            String engineTaskId = taskIndex.firstTodo(equipPlanId);
            if (engineTaskId != null) {
                Map<String, Object> r = bpm.complete(engineTaskId, userId(request), Map.of());
                if (!"success".equals(r.get("result"))) {
                    return fail("完成设施维护任务失败（流程未推进）：" + r.get("message"));
                }
            }
            int n = query.finishEquipTask(equipTaskId, query.taskStatusValue("4"));
            return n > 0 ? success("完成设施维护任务信息成功！")
                    : fail("操作设施维护任务失败！任务不存在或状态未变化");
        }
        return fail("操作测漏信息失败！该任务不属于你办理或传入TaskId值不正确！");
    }

    public static Map<String, Object> normalizeEquipCreateForm(Map<String, String> form) {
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

    @RequestMapping(value = {"/equip/go2AddEquipPlan", "/equip/go2AddEquipPlan.do",
            "/equip/go2AddEquipPlan.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2AddEquipPlan(@RequestParam Map<String, String> form,
                                               HttpServletRequest request) {
        String equipPlanId = trimToNull(form.get("equipPlanId"));
        if (equipPlanId == null) {
            equipPlanId = UUID.randomUUID().toString();
        }
        Map<String, Object> plan = normalizeEquipCreateForm(form);
        plan.put("equipPlanId", equipPlanId);

        if (query.insertEquipPlan(plan) <= 0) {
            return fail("业务操作失败！");
        }
        Map<String, Object> r = bpm.start(flowEquip, equipPlanId, userId(request), Map.of());
        if (!"success".equals(r.get("result"))) {
            return fail("添加设施维护计划失败（流程未启动）：" + r.get("message"));
        }
        query.updateEquipPlanFlow(equipPlanId, 1, "已申请", 0, str(r.get("processInstanceId")));
        return success("添加设施维护计划信息成功！");
    }

    @RequestMapping(value = {"/equip/go2SubmitEquipPlan", "/equip/go2SubmitEquipPlan.do",
            "/equip/go2SubmitEquipPlan.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2SubmitEquipPlan(@RequestParam Map<String, String> form,
                                                  HttpServletRequest request) {
        List<Map<String, Object>> items = parseArray(form.get("equipPlanIdTaskIdJson"));
        if (items.isEmpty()) {
            return fail("业务操作失败！");
        }
        String uid = userId(request);
        for (Map<String, Object> it : items) {
            String planId = str(it.get("equipPlanId"));
            String taskId = trimToNull(str(it.get("taskId")));
            if (taskId == null) {
                taskId = taskIndex.resolve(planId, "UserTask25");
            }
            if (planId == null || taskId == null) {
                return fail("业务操作失败！未找到当前用户的「提交」待办，请刷新后重试");
            }
            if (query.updateEquipPlanFlow(planId, 2, "已提交", null, null) <= 0) {
                return fail("业务操作失败！计划不存在：" + planId);
            }
            Map<String, Object> r = bpm.complete(taskId, uid, Map.of("equipAction", "2"));
            if (!"success".equals(r.get("result"))) {
                return fail("提交失败（流程未推进）：" + r.get("message"));
            }
        }
        return success("提交设施维护计划信息成功！");
    }

    @RequestMapping(value = {"/equip/go2deleteEquipPlan", "/equip/go2deleteEquipPlan.do",
            "/equip/go2deleteEquipPlan.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2deleteEquipPlan(@RequestParam Map<String, String> form,
                                                  HttpServletRequest request) {
        List<Map<String, Object>> items = parseArray(form.get("equipPlanIdTaskIdJson"));
        if (items.isEmpty()) {
            return fail("业务操作失败！");
        }
        String uid = userId(request);
        for (Map<String, Object> it : items) {
            String planId = str(it.get("equipPlanId"));
            String taskId = trimToNull(str(it.get("taskId")));
            if (taskId == null) {
                taskId = taskIndex.resolve(planId, "UserTask25");
            }
            if (planId == null || taskId == null) {
                return fail("业务操作失败！未找到当前用户的「删除」待办，请刷新后重试");
            }

            Map<String, Object> r = bpm.complete(taskId, uid, Map.of("equipAction", "-1"));
            if (!"success".equals(r.get("result"))) {
                return fail("删除失败（流程未结束）：" + r.get("message"));
            }
            if (query.deleteEquipPlan(planId) <= 0) {
                return fail("业务操作失败！计划不存在：" + planId);
            }
        }
        return success("删除设施维护计划信息成功！");
    }

    @RequestMapping(value = {"/equip/go2generateEquipTask", "/equip/go2generateEquipTask.do",
            "/equip/go2generateEquipTask.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2generateEquipTask(@RequestParam Map<String, String> form,
                                                    HttpServletRequest request) {
        String equipPlanId = trimToNull(form.get("equipPlanId"));
        if (equipPlanId == null) {
            return fail("业务操作失败！");
        }

        Map<String, Object> plan = query.selectEquipPlanDetail(equipPlanId);
        if (plan == null) {
            return fail("业务操作失败！计划不存在：" + equipPlanId);
        }
        if (Integer.valueOf(2).equals(asInt(plan.get("generateTaskStatus")))) {
            return fail("该计划已生成任务单，请勿重复生成");
        }
        String taskId = trimToNull(form.get("taskId"));
        if (taskId == null) {
            taskId = taskIndex.resolve(equipPlanId, "UserTask41");
        }
        if (taskId == null) {
            return fail("未找到当前用户的「生成任务单」待办，请刷新后重试");
        }
        String equipTaskId = UUID.randomUUID().toString();

        if (query.insertEquipTask(equipTaskId, equipPlanId, 0, query.taskStatusValue("0")) <= 0) {
            return fail("业务操作失败！");
        }
        query.updateEquipPlanFlow(equipPlanId, null, null, 2, null);
        if (taskId != null) {
            Map<String, Object> vars = new HashMap<>();
            vars.put("equipTaskId", equipTaskId);
            vars.put("taskStatus", 1);
            Map<String, Object> r = bpm.complete(taskId, userId(request), vars);
            if (!"success".equals(r.get("result"))) {
                return fail("生成任务单失败（流程未推进）：" + r.get("message"));
            }
        }
        return success("生成设施维护任务单成功！");
    }

    @RequestMapping(value = {"/equip/go2ApprovalEquipPlan", "/equip/go2ApprovalEquipPlan.do",
            "/equip/go2ApprovalEquipPlan.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2ApprovalEquipPlan(@RequestParam Map<String, String> form,
                                                    HttpServletRequest request) {
        List<Map<String, Object>> items = parseArray(form.get("equipPlanIdTaskIdJson"));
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
        for (Map<String, Object> it : items) {
            String planId = str(it.get("equipPlanId"));
            String taskId = trimToNull(str(it.get("taskId")));
            if (taskId == null) {
                taskId = taskIndex.resolve(planId, "UserTask27");
            }
            if (planId == null || taskId == null) {
                return fail("业务操作失败！未找到当前用户的「审批」待办，请刷新后重试");
            }
            if (query.updateEquipPlanApproval(planId, status, form.get("approveReason")) <= 0) {
                return fail("业务操作失败！计划不存在：" + planId);
            }
            Map<String, Object> r = bpm.complete(taskId, uid, Map.of("isSubmit", isSubmit));
            if (!"success".equals(r.get("result"))) {
                return fail("审批失败（流程未推进）：" + r.get("message"));
            }
        }
        return success("审批设施维护计划信息成功！");
    }

    @RequestMapping(value = {"/equip/go2EquipTaskAllot", "/equip/go2EquipTaskAllot.do",
            "/equip/go2EquipTaskAllot.mvc"}, method = RequestMethod.POST)
    public Map<String, String> go2EquipTaskAllot(@RequestParam Map<String, String> form,
                                                 HttpServletRequest request) {

        List<Map<String, Object>> items = parseArray(form.get("equipPlanIdEquipTaskIdGzlTaskIdJson"));
        if (items.isEmpty()) {
            return fail("业务操作失败！");
        }
        String equipManId = trimToNull(form.get("equipManId"));
        if (equipManId == null) {
            return fail("业务操作失败！维护人员为空");
        }
        String uid = userId(request);
        for (Map<String, Object> it : items) {
            String equipTaskId = str(it.get("equipTaskId"));
            String planId = str(it.get("equipPlanId"));
            String taskId = trimToNull(str(it.get("taskId") != null ? it.get("taskId") : it.get("gzlTaskId")));
            if (equipTaskId == null) {
                return fail("业务操作失败！任务单为空");
            }
            if (taskId == null) {
                taskId = taskIndex.resolve(planId, "UserTask44");
            }
            if (taskId == null) {
                return fail("业务操作失败！未找到当前用户的「任务分配」待办，请刷新后重试");
            }

            if (query.assignEquipTask(equipTaskId, equipManId, query.taskStatusValue("1")) <= 0) {
                return fail("业务操作失败！任务单不存在：" + equipTaskId);
            }
            if (taskId != null) {
                Map<String, Object> vars = new HashMap<>();
                vars.put("equipManIdList", equipManId);
                vars.put("taskStatus", 2);
                Map<String, Object> r = bpm.complete(taskId, uid, vars);
                if (!"success".equals(r.get("result"))) {
                    return fail("派单失败（流程未推进）：" + r.get("message"));
                }
            }
        }
        return success("分配设施维护任务成功！");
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
            route("/equip/equipstate.do", "equip.equipstate", "equiptime(yyyy-MM 或更细),username", "verified"),
            route("/equip/getEquipPlanDetailByEquipPlanId.do", "equip.getEquipPlanDetailByEquipPlanId", "equipPlanId", "verified"),
            route("/equip/go2UpdateEquipPlan.do", "equip.go2UpdateEquipPlan", "equipPlanId+表单字段(POST)", "verified"),
            route("/equip/getUserListByDeptId.do", "equip.getUserListByDeptId", "deptId(POST)", "verified"),
            route("/equip/getEquipManGroupMemberByGroupId.do", "equip.getEquipManGroupMemberByGroupId", "groupId(POST)", "verified"),
            route("/equip/getJudgmentWorkFlowTaskId.do", "equip.getJudgmentWorkFlowTaskId", "taskId(POST)，引擎任务表只读判定", "verified"),
            route("/equip/getBatchJudgmentWorkFlowTaskId.do", "equip.getBatchJudgmentWorkFlowTaskId", "taskIdsStr(POST，逗号分隔)", "verified"),
            route("/equip/go2EquipMobileTask.do", "equip.go2EquipMobileTask", "operating,equipTaskId,equipPlanId,taskId,taskStatus,...(POST)", "verified: submit/finish 均真写"),
            route("/equip/go2AddEquipPlan.do", "equip.go2AddEquipPlan", "EquipPlan 表单(POST)", "verified"),
            route("/equip/go2SubmitEquipPlan.do", "equip.go2SubmitEquipPlan", "equipPlanIdTaskIdJson(POST)", "verified"),
            route("/equip/go2deleteEquipPlan.do", "equip.go2deleteEquipPlan", "equipPlanIdTaskIdJson(POST)", "verified"),
            route("/equip/go2generateEquipTask.do", "equip.go2generateEquipTask", "equipPlanId,taskId(POST)", "verified"),
            route("/equip/go2ApprovalEquipPlan.do", "equip.go2ApprovalEquipPlan", "equipPlanIdTaskIdJson,isSubmit,approveReason(POST)", "verified"),
            route("/equip/go2EquipTaskAllot.do", "equip.go2EquipTaskAllot", "equipPlanIdEquipTaskIdGzlTaskIdJson,equipManId(POST)", "verified"),

            route("/equip/plan/list.do", "equip.plan.list", "planMan,planMonth,isSubmit,pageNo,pageSize(GET，默认 10)", "verified"),
            route("/equip/approve/list.do", "equip.approve.list", "planMan,planMonth,isSubmit,pageNo,pageSize(GET，默认 10)", "verified"),
            route("/equip/task/list.do", "equip.task.list", "equipMan,planMonth,taskStatus,isSend,pageNo,pageSize(GET，默认 10)", "verified"),
            route("/equip/groups.do", "equip.groups", "无(GET)", "verified"),
            route("/equip/report.do", "equip.report", "deptId,userId,planMonth,pageNo,pageSize(GET)", "verified"),

            route("/equip/plans/{id}/tasks.do", "equip.planTasks", "id(路径，equipPlanId；GET)", "verified"),
            route("/equip/report/events.do", "equip.reportEvents", "userId,planMonth,pageNo,pageSize(GET)", "verified"),
            route("/equip/report/export.do", "equip.reportExport", "deptId,userId,planMonth(GET)，返回 xlsx 二进制流（Bearer）", "verified"));

    @RequestMapping({"/equip/_routes", "/equip/_routes.do", "/equip/_routes.mvc"})
    public Map<String, Object> routes() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", "equip-service");
        data.put("routeCount", ROUTES.size());
        data.put("wire", "裸数组/裸对象/直写文本/result-message 双形态并存（照老系统），包络仅用于 401 与本表");
        data.put("routes", new ArrayList<>(ROUTES));
        return CodeEnvelope.success(data).toMap();
    }

    @RequestMapping({"/equip/plan/list", "/equip/plan/list.do", "/equip/plan/list.mvc"})
    public Map<String, Object> planList(@RequestParam(required = false) String planMan,
                                        @RequestParam(required = false) Integer planMonth,
                                        @RequestParam(required = false) Integer isSubmit,
                                        @RequestParam(defaultValue = "1") int pageNo,

                                        @RequestParam(defaultValue = "10") int pageSize) {
        try {
            EquipQueryPort.PlanPage page = query.selectEquipPlans(
                    planMan, planMonth, isSubmit == null ? null : List.of(isSubmit), pageNo, pageSize);
            return pageEnvelope(page.dataList(), page.pageNo(), page.pageSize(), page.total());
        } catch (Exception e) {
            return pageFailure(e, pageNo, pageSize);
        }
    }

    @RequestMapping({"/equip/approve/list", "/equip/approve/list.do", "/equip/approve/list.mvc"})
    public Map<String, Object> approveList(@RequestParam(required = false) String planMan,
                                           @RequestParam(required = false) Integer planMonth,
                                           @RequestParam(required = false) Integer isSubmit,
                                           @RequestParam(defaultValue = "1") int pageNo,
                                           @RequestParam(defaultValue = "10") int pageSize) {

        List<Integer> statuses = isSubmit == null ? List.of(2, 3, 4) : List.of(isSubmit);
        try {
            EquipQueryPort.PlanPage page = query.selectEquipPlans(
                    planMan, planMonth, statuses, pageNo, pageSize);
            return pageEnvelope(page.dataList(), page.pageNo(), page.pageSize(), page.total());
        } catch (Exception e) {
            return pageFailure(e, pageNo, pageSize);
        }
    }

    @RequestMapping({"/equip/task/list", "/equip/task/list.do", "/equip/task/list.mvc"})
    public Map<String, Object> taskList(@RequestParam(required = false) String equipMan,
                                        @RequestParam(required = false) Integer planMonth,
                                        @RequestParam(required = false) String taskStatus,
                                        @RequestParam(required = false) Integer isSend,
                                        @RequestParam(defaultValue = "1") int pageNo,
                                        @RequestParam(defaultValue = "10") int pageSize) {
        try {
            EquipQueryPort.TaskPage page = query.selectEquipTasks(
                    equipMan, planMonth, taskStatus, isSend, pageNo, pageSize);
            return pageEnvelope(page.dataList(), page.pageNo(), page.pageSize(), page.total());
        } catch (Exception e) {
            return pageFailure(e, pageNo, pageSize);
        }
    }

    @RequestMapping({"/equip/plans/{id}/tasks", "/equip/plans/{id}/tasks.do",
            "/equip/plans/{id}/tasks.mvc"})
    public Map<String, Object> planTasks(@PathVariable("id") String id) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("equipPlanId", id);
        try {
            EquipQueryPort.PlanTasks tasks = query.selectEquipPlanTasks(id);
            data.put("equipPlanId", tasks.equipPlanId());
            data.put("dataList", tasks.dataList());
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("code", 0);
            r.put("msg", "success");
            r.put("data", data);
            return r;
        } catch (Exception e) {
            data.put("dataList", List.of());
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("code", 1);
            r.put("msg", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            r.put("data", data);
            return r;
        }
    }

    @RequestMapping({"/equip/groups", "/equip/groups.do", "/equip/groups.mvc"})
    public List<Map<String, Object>> groups() {
        return query.selectEquipGroups();
    }

    private static Map<String, Object> pageEnvelope(List<Map<String, Object>> list,
                                                    int pageNo, int pageSize, long total) {
        int pn = Math.max(pageNo, 1);
        int ps = Math.max(pageSize, 1);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", list);
        data.put("pageNo", pn);
        data.put("pageSize", ps);
        data.put("total", total);
        data.put("pages", (int) ((total + ps - 1) / ps));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", 0);
        r.put("msg", "success");
        r.put("data", data);
        return r;
    }

    private static Map<String, Object> pageFailure(Exception e, int pageNo, int pageSize) {
        Map<String, Object> r = pageEnvelope(List.of(), pageNo, pageSize, 0L);
        r.put("code", 1);
        r.put("msg", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        return r;
    }

    @RequestMapping({"/equip/report", "/equip/report.do", "/equip/report.mvc"})
    public Map<String, Object> equipReport(@RequestParam(value = "deptId", required = false) String deptId,
                                            @RequestParam(value = "userId", required = false) String userId,
                                            @RequestParam(value = "planMonth", required = false) String planMonth,
                                            @RequestParam(value = "pageNo", defaultValue = "1") int pageNo,
                                            @RequestParam(value = "pageSize", defaultValue = "20") int pageSize) {
        try {
            EquipQueryPort.ReportPage page = query.selectEquipReport(deptId, userId, planMonth, pageNo, pageSize);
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

    @RequestMapping(value = {"/equip/report/events", "/equip/report/events.do",
            "/equip/report/events.mvc"}, method = RequestMethod.GET)
    public Map<String, Object> equipReportEvents(
            @RequestParam(value = "userId", required = false) String userId,
            @RequestParam(value = "planMonth", required = false) String planMonth,
            @RequestParam(value = "pageNo", defaultValue = "1") int pageNo,
            @RequestParam(value = "pageSize", defaultValue = "20") int pageSize) {
        try {
            EquipQueryPort.ReportPage page =
                    query.selectEquipReportEvents(userId, planMonth, pageNo, pageSize);
            return pageEnvelope(page.dataList(), page.pageNo(), page.pageSize(), page.total());
        } catch (Exception e) {
            return pageFailure(e, pageNo, pageSize);
        }
    }

    @RequestMapping(value = {"/equip/report/export", "/equip/report/export.do",
            "/equip/report/export.mvc"}, method = RequestMethod.GET)
    public ResponseEntity<byte[]> equipReportExport(
            @RequestParam(value = "deptId", required = false) String deptId,
            @RequestParam(value = "userId", required = false) String userId,
            @RequestParam(value = "planMonth", required = false) String planMonth) {
        List<Map<String, Object>> rows =
                query.selectEquipReportExportRows(deptId, userId, planMonth);
        List<Map<String, Object>> events =
                query.selectEquipReportEvents(userId, planMonth, 1, 200).dataList();
        byte[] body = XlsxWriter.equipReport("设施维护报表统计", rows, events);

        String ascii = "equip-report.xlsx";
        String cn = "设施维护报表统计.xlsx";
        String encoded;
        try {
            encoded = java.net.URLEncoder.encode(cn, java.nio.charset.StandardCharsets.UTF_8)
                    .replace("+", "%20");
        } catch (Exception e) {
            encoded = ascii;
        }
        return ResponseEntity.ok()
                .header("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .header("Content-Disposition",
                        "attachment; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded)
                .body(body);
    }
}
