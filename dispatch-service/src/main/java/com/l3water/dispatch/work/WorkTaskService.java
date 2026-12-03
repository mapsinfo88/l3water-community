package com.l3water.dispatch.work;

import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.l3water.dispatch.bpm.BpmClient;

@Service
public class WorkTaskService {

    private static final Logger log = LoggerFactory.getLogger(WorkTaskService.class);

    private static final com.fasterxml.jackson.databind.ObjectMapper FORM_MAPPER =
            new com.fasterxml.jackson.databind.ObjectMapper();

    static final String NOT_DONE = "1";
    static final String RECEIVE = "2";
    static final String ALREADY_DONE = "3";
    static final String FINISH = "4";
    static final String CONFIRMED = "5";
    static final String REFUSED = "-1";

    static final String MSG_SUBMIT_OK = "任务提交成功！";
    static final String MSG_SUBMIT_FAIL = "表单数据保存成功，但未成功提交到下一节点，请到电脑端操作！";

    private final WorkQueryPort db;
    private final BpmClient bpm;
    private final WorkFlowProperties flow;

    private final com.l3water.dispatch.timeout.DeadlinePolicy deadlinePolicy;

    private final WorkCompensationPort compensation;

    @org.springframework.beans.factory.annotation.Autowired
    public WorkTaskService(WorkQueryPort db, BpmClient bpm, WorkFlowProperties flow,
                           com.l3water.dispatch.timeout.DeadlinePolicy deadlinePolicy,
                           org.springframework.beans.factory.ObjectProvider<WorkCompensationPort> compensation) {
        this(db, bpm, flow, deadlinePolicy, compensation.getIfAvailable());
    }

    public WorkTaskService(WorkQueryPort db, BpmClient bpm, WorkFlowProperties flow,
                           com.l3water.dispatch.timeout.DeadlinePolicy deadlinePolicy,
                           WorkCompensationPort compensation) {
        this.db = db;
        this.bpm = bpm;
        this.flow = flow;
        this.deadlinePolicy = deadlinePolicy;
        this.compensation = compensation;
    }

    public WorkTaskService(WorkQueryPort db, BpmClient bpm, WorkFlowProperties flow) {
        this(db, bpm, flow, new com.l3water.dispatch.timeout.DeadlinePolicy(), (WorkCompensationPort) null);
    }

    public static class R {
        public final boolean ok;
        public final String message;
        public final String nextTaskId;

        private R(boolean ok, String message, String nextTaskId) {
            this.ok = ok;
            this.message = message;
            this.nextTaskId = nextTaskId;
        }

        static R ok(String message, String nextTaskId) {
            return new R(true, message, nextTaskId);
        }

        static R fail(String message) {
            return new R(false, message, null);
        }
    }

    public R make(WorkDomain d, Map<String, Object> form, String eventId,
                  String formtype, String parentFormId, String userId) {

        boolean fromParent = parentFormId != null && !parentFormId.isBlank();
        String operatorIn = str(form.get("operator"));
        if (!fromParent && (operatorIn == null || operatorIn.isBlank())) {
            return R.fail("请选择接单人后再派工");
        }
        Map<String, Object> row = new LinkedHashMap<>(form);

        String id = uuid16();
        row.put(d.pk.toLowerCase(), id);
        row.put("event_id", eventId);
        row.put("task_state", NOT_DONE);
        Date sendTime = new Date();
        row.put("send_time", sendTime);
        row.put("sender", userId);

        Date deadline = deadlinePolicy.compute(d, form, sendTime);
        if (deadline != null) {
            row.put("deadline", deadline);
        }
        int n = db.insertRow(d, row);
        if (n <= 0) {
            return R.fail("业务操作失败！");
        }

        WorkDomain parent = WorkDomain.byPath(formtype == null ? "" : formtype);
        if (parent == null && formtype != null) {
            parent = switch (formtype.toUpperCase()) {
                case "LEAK" -> WorkDomain.LEAK;
                case "ILLRUNWATER" -> WorkDomain.ILL_RUN_WATER;
                case "EQUIP" -> WorkDomain.EQUIP;
                case "REPAIR" -> WorkDomain.REPAIR;
                default -> null;
            };
        }
        if (parent != null && parentFormId != null && !parentFormId.isBlank()) {
            db.linkParent(parent, parentFormId, d.pk, id);
        } else {
            db.updateEventAfterSend(eventId, sendTypeOf(d), new Date());
        }

        Map<String, Object> vars = new HashMap<>();
        List<String> operators = new java.util.ArrayList<>();
        String operator = str(row.get("operator"));
        if (operator != null) {
            operators.add(operator);
        }
        vars.put("operatorList", operators);
        Map<String, Object> started = bpm.start(flow.versionOf(d), id, userId, vars);
        if (!"success".equals(str(started.get("result")))) {

            String reason = str(started.get("message"));
            String code = str(row.get("code"));
            log.warn("起流程失败：domain={} 工单={} 单号={} versionId={} 原因={}",
                    d, id, code, flow.versionOf(d), reason);
            return R.fail("业务操作失败！流程未启动（"
                    + (reason == null || reason.isBlank() ? "bpm-adapter 未返回原因" : reason)
                    + "），任务单「" + (code == null ? id : code)
                    + "」已写入但未进入流程，请清理该单后重派");
        }
        Map<String, Object> patch = new LinkedHashMap<>();
        String processInstanceId = str(started.get("processInstanceId"));
        patch.put("process_id", processInstanceId);

        applyAfterFlow(d, id, "make", patch, processInstanceId, userId);
        return R.ok(MSG_SUBMIT_OK, str(started.get("taskId")));
    }

    public R accept(WorkDomain d, String id, String taskId, String userId) {
        Map<String, Object> row = db.selectRow(d, id);
        if (row == null) {
            return R.fail("该任务单不存在");
        }
        String state = str(row.get("task_state"));
        if (RECEIVE.equals(state)) {

            log.info("重复接单按幂等成功处理：domain={} 工单={} state={}", d, id, state);
            return R.ok(MSG_SUBMIT_OK, resolveTaskId(row));
        }
        if (ALREADY_DONE.equals(state) || FINISH.equals(state) || CONFIRMED.equals(state)) {

            return R.fail("该任务单已经完成，无需再接单");
        }
        R r = claimAndComplete(resolveTaskId(row), userId, Map.<String, Object>of("accept", "true"));
        if (!r.ok) {
            return r;
        }
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("task_state", RECEIVE);
        applyAfterFlow(d, id, "accept", patch, str(row.get("process_id")), userId);
        return R.ok(MSG_SUBMIT_OK, r.nextTaskId);
    }

    private boolean applyAfterFlow(WorkDomain d, String id, String operation,
                                   Map<String, Object> patch, String procInstId, String userId) {
        try {
            int n = db.updateRow(d, id, patch);
            if (n > 0) {
                return true;
            }
            recordCompensation(d, id, operation, patch, procInstId, userId, "业务写入影响 0 行");
            return false;
        } catch (RuntimeException e) {
            recordCompensation(d, id, operation, patch, procInstId, userId,
                    "业务写入异常：" + e.getMessage());
            throw e;
        }
    }

    private void recordCompensation(WorkDomain d, String id, String operation,
                                    Map<String, Object> patch, String procInstId,
                                    String userId, String reason) {
        log.error("写链残留：domain={} 工单={} 动作={} 原因={}", d, id, operation, reason);
        if (compensation == null || patch.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> e : patch.entrySet()) {
            try {
                compensation.record(null, d, id, operation, e.getKey(),
                        stringifyForLedger(e.getValue()),
                        null, procInstId, reason, userId);
            } catch (RuntimeException ex) {
                log.warn("补偿台账登记失败（不影响主流程）：列={}", e.getKey(), ex);
            }
        }
    }

    private void recordFormCompensation(WorkDomain d, String id, Map<String, Object> patch,
                                        String procInstId, String userId, String reason) {
        log.error("写链残留(表单)：domain={} 工单={} 原因={}", d, id, reason);
        if (compensation == null || patch.isEmpty()) {
            return;
        }
        try {
            Map<String, String> snapshot = new java.util.LinkedHashMap<>();
            for (Map.Entry<String, Object> e : patch.entrySet()) {
                snapshot.put(e.getKey(), stringifyForLedger(e.getValue()));
            }
            compensation.recordForm(null, d, id, "submit",
                    FORM_MAPPER.writeValueAsString(snapshot), procInstId, reason, userId);
        } catch (RuntimeException | com.fasterxml.jackson.core.JsonProcessingException ex) {
            log.warn("表单快照登记失败（不影响主流程）", ex);
        }
    }

    private static String stringifyForLedger(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof java.util.Date date) {
            return java.time.LocalDateTime
                    .ofInstant(date.toInstant(), java.time.ZoneId.systemDefault())
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        }
        return String.valueOf(v);
    }

    public R refuse(WorkDomain d, String id, String taskId, String userId) {
        Map<String, Object> row = db.selectRow(d, id);
        if (row == null) {
            return R.fail("该任务单不存在");
        }
        String state = str(row.get("task_state"));
        if (RECEIVE.equals(state) || ALREADY_DONE.equals(state) || FINISH.equals(state)) {
            return R.fail("该任务单已经接单，不能再拒单了");
        }
        R r = claimAndComplete(resolveTaskId(row), userId, Map.<String, Object>of("accept", "false"));
        if (!r.ok) {
            return r;
        }
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("task_state", REFUSED);
        applyAfterFlow(d, id, "refuse", patch, str(row.get("process_id")), userId);
        return R.ok(MSG_SUBMIT_OK, r.nextTaskId);
    }

    public R submitMobile(WorkDomain d, String id, Map<String, Object> form,
                          String fileNames, String videoFileNames, String userId) {
        Map<String, Object> row = db.selectRow(d, id);
        if (row == null) {
            return R.fail("该任务单不存在");
        }
        String state = str(row.get("task_state"));
        if (NOT_DONE.equals(state)) {
            return R.fail("请先接单，再继续操作");
        }
        if (FINISH.equals(state) || CONFIRMED.equals(state)) {

            log.info("重复提交终态单，按幂等成功处理：domain={} 工单={} state={}", d, id, state);
            return R.ok(MSG_SUBMIT_OK, resolveTaskId(row));
        }
        if (REFUSED.equals(state)) {
            return R.fail("已经拒单，不能继续操作");
        }
        Map<String, Object> patch = new LinkedHashMap<>(form);

        Object reasonTotal = patch.remove("cutwaterReasonTotal");
        if (reasonTotal == null) {
            reasonTotal = patch.remove("cutwaterreasontotal");
        }
        boolean hasPhoto = fileNames != null && !fileNames.isBlank();
        boolean hasVideo = videoFileNames != null && !videoFileNames.isBlank();
        if (hasPhoto || hasVideo) {

            String batchNum = str(row.get("batch_num"));
            if (hasPhoto) {
                batchNum = saveFiles(fileNames, userId, batchNum);
            }
            if (hasVideo) {
                batchNum = saveFiles(videoFileNames, userId, batchNum);
            }
            patch.put("batch_num", batchNum);

            if (hasPhoto && fileNames.length() <= db.columnLength(d, "image")) {
                patch.put("image", fileNames);
            }
            if (hasVideo && videoFileNames.length() <= db.columnLength(d, "video")) {
                patch.put("video", videoFileNames);
            }
        }
        patch.put("task_state", ALREADY_DONE);
        int written;
        try {
            written = db.updateRow(d, id, patch);
        } catch (RuntimeException e) {
            recordFormCompensation(d, id, patch, str(row.get("process_id")), userId,
                    "表单写入异常：" + e.getMessage());
            throw e;
        }
        if (written <= 0) {
            recordFormCompensation(d, id, patch, str(row.get("process_id")), userId,
                    "表单写入影响 0 行");
            return R.fail("业务操作失败！");
        }
        if (d == WorkDomain.WATER_SUPPLY && reasonTotal != null) {
            List<String> reasons = new java.util.ArrayList<>();
            for (String raw : String.valueOf(reasonTotal).split(",")) {
                String t = raw.trim();

                if (t.matches("[1-6]") && !reasons.contains(t)) {
                    reasons.add(t);
                }
            }
            db.replaceCutWaterReasons(id, reasons);
        }
        return R.ok(null, null);
    }

    public R finishMobile(WorkDomain d, String id, String taskId, String userId) {
        Map<String, Object> row = db.selectRow(d, id);
        if (row == null) {
            return R.fail("该任务单不存在");
        }
        String state = str(row.get("task_state"));
        if (NOT_DONE.equals(state)) {
            return R.fail("请先接单，再继续操作");
        }
        if (REFUSED.equals(state)) {
            return R.fail("已经拒单，不能继续操作");
        }
        if (CONFIRMED.equals(state)) {
            return R.fail("已经结单，不能继续操作");
        }
        if (FINISH.equals(state)) {

            log.info("重复结单按幂等成功处理：domain={} 工单={} state={}", d, id, state);
            return R.ok(MSG_SUBMIT_OK, null);
        }

        String engineTaskId = resolveTaskId(row);
        String nextTaskId = null;
        if (engineTaskId != null) {
            R r = claimAndComplete(engineTaskId, userId, Map.<String, Object>of());
            if (!r.ok) {
                return r;
            }
            nextTaskId = r.nextTaskId;
        } else {
            R deny = decideWithoutNode(d, id, row, "完工");
            if (deny != null) {
                return deny;
            }
        }
        Date now = new Date();
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("task_state", FINISH);
        patch.put("finish_time", now);
        boolean landed = applyAfterFlow(d, id, "finish", patch, str(row.get("process_id")), userId);
        String eventId = str(row.get("event_id"));
        if (eventId != null) {

            if (landed) {
                db.updateEventFinishTime(eventId, now);
            } else {
                log.warn("业务表未落库，跳过事件完工时间：event={} 工单={}", eventId, id);
            }
        }
        return R.ok(MSG_SUBMIT_OK, nextTaskId);
    }

    public R finishTask(WorkDomain d, String id, String taskId, String userId) {
        Map<String, Object> row = db.selectRow(d, id);
        if (row == null) {
            return R.fail("该任务单不存在");
        }
        if (CONFIRMED.equals(str(row.get("task_state")))) {

            log.info("重复结单按幂等成功处理：domain={} 工单={}", d, id);
            return R.ok(MSG_SUBMIT_OK, null);
        }
        String engineTaskId = resolveTaskId(row);
        String nextTaskId = null;
        if (engineTaskId != null) {
            R r = claimAndComplete(engineTaskId, userId, Map.<String, Object>of());
            if (!r.ok) {
                return r;
            }
            nextTaskId = r.nextTaskId;
        } else {

            R deny = decideWithoutNode(d, id, row, "结单");
            if (deny != null) {
                return deny;
            }
        }
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("task_state", CONFIRMED);
        applyAfterFlow(d, id, "confirm", patch, str(row.get("process_id")), userId);
        return R.ok(MSG_SUBMIT_OK, nextTaskId);
    }

    private String resolveTaskId(Map<String, Object> row) {
        String procInstId = str(row.get("process_id"));
        if (procInstId == null || procInstId.isBlank()) {
            return null;
        }
        List<Map<String, Object>> tasks = bpm.activeTasks(procInstId);
        if (tasks == null || tasks.isEmpty()) {
            return null;
        }
        return str(tasks.get(0).get("taskId"));
    }

    private R decideWithoutNode(WorkDomain d, String id, Map<String, Object> row, String action) {
        String procInstId = str(row.get("process_id"));
        if (procInstId == null || procInstId.isBlank()) {
            log.warn("{}降级：工单无流程实例（老数据），只写业务状态 domain={} id={}", action, d, id);
            return null;
        }
        Boolean active = bpm.processActive(procInstId);
        if (active == null) {
            log.warn("{}失败：bpm-adapter 不可用，未改业务状态 domain={} id={} procInstId={}",
                    action, d, id, procInstId);
            return R.fail("流程服务暂时不可用，本次未" + action + "，请稍后重试");
        }
        if (active) {
            log.warn("{}失败：流程仍在运行但无待办节点 domain={} id={} procInstId={}",
                    action, d, id, procInstId);
            return R.fail("流程仍在进行中，但没有待你办理的节点，请刷新后重试；仍不行请联系管理员");
        }
        log.warn("{}降级：流程已结束，只写业务状态 domain={} id={} procInstId={}",
                action, d, id, procInstId);
        return null;
    }

    private R claimAndComplete(String taskId, String userId, Map<String, Object> vars) {
        if (taskId == null || taskId.isBlank()) {
            return R.fail("操作失败！该任务不属于你办理或传入TaskId值不正确！");
        }
        Map<String, Object> claimed = bpm.claim(taskId, userId);

        if ("fail".equals(str(claimed.get("result")))
                && String.valueOf(claimed.get("message")).contains("不存在")) {
            return R.fail("操作失败！该任务不属于你办理或传入TaskId值不正确！");
        }
        Map<String, Object> done = bpm.complete(taskId, userId, vars);
        if (!"success".equals(str(done.get("result")))) {
            return R.fail(MSG_SUBMIT_FAIL);
        }
        return R.ok(MSG_SUBMIT_OK, str(done.get("taskId")));
    }

    private static String sendTypeOf(WorkDomain d) {
        return switch (d) {
            case LEAK -> "LEAK";
            case EQUIP -> "EQUIP";
            case REPAIR -> "REPAIR";
            case ILL_RUN_WATER -> "ILLRUNWATER";
            case WATER_SUPPLY -> "WATERSUPPLY";
            case LOCATION -> null;
        };
    }

    private String saveFiles(String fileNames, String userId, String batchNum) {
        String batch = (batchNum == null || batchNum.isBlank()) ? db.nextBatchNum() : batchNum;
        String dir = batch.length() >= 8
                ? batch.substring(0, 4) + "/" + batch.substring(4, 6) + "/" + batch.substring(6, 8) + "/" + batch + "/"
                : batch + "/";
        for (String name : fileNames.split(",")) {
            String n = name.trim();
            if (n.isEmpty()) {
                continue;
            }
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("id", uuid16());
            a.put("batchNum", batch);
            a.put("fileName", n);
            a.put("fileSuffix", n.contains(".") ? n.substring(n.lastIndexOf('.') + 1) : "");
            a.put("path", dir);
            a.put("fromUser", userId);
            a.put("createTime", new Date());
            db.insertAttachment(a);
        }
        return batch;
    }

    static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    static String uuid16() {
        String u = java.util.UUID.randomUUID().toString().replace("-", "");
        return u.substring(0, 16);
    }
}
