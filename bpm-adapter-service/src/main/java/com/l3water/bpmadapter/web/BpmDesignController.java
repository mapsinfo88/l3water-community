package com.l3water.bpmadapter.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.act.ActTaskQueryStore;
import com.l3water.bpmadapter.admin.BpmDefinitionAdminService;
import com.l3water.bpmadapter.admin.BpmFormBindingService;
import com.l3water.bpmadapter.admin.BpmInstanceAdminService;
import com.l3water.bpmadapter.admin.FormBindingWriteService;
import com.l3water.bpmadapter.engine.BpmDefinitionLoader;
import com.l3water.bpmadapter.engine.BpmDiagramSupport;
import com.l3water.bpmadapter.engine.BpmXmlGuard;
import com.l3water.bpmadapter.engine.BpmnCapabilities;
import com.l3water.bpmadapter.engine.BpmnProcess;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/bpm/design")
public class BpmDesignController {

    private final JdbcTemplate jdbc;
    private final BpmDefinitionLoader loader;
    private final BpmDefinitionAdminService admin;
    private final BpmInstanceAdminService instanceAdmin;
    private final BpmFormBindingService formBinding;
    private final FormBindingWriteService formBindingWrite;

    private final ActTaskQueryStore taskQueries;

    public BpmDesignController(@Qualifier("bpmJdbcTemplate") JdbcTemplate jdbc, BpmDefinitionLoader loader,
                               BpmDefinitionAdminService admin, BpmInstanceAdminService instanceAdmin,
                               BpmFormBindingService formBinding, FormBindingWriteService formBindingWrite) {
        this.jdbc = jdbc;
        this.loader = loader;
        this.admin = admin;
        this.instanceAdmin = instanceAdmin;
        this.formBinding = formBinding;
        this.formBindingWrite = formBindingWrite;
        this.taskQueries = new ActTaskQueryStore(jdbc);
    }

    @GetMapping(value = "/definitions", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> definitions(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String deployStatus,
            @RequestParam(required = false) String typeId,
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "20") int pageSize) {
        int p = pageNo < 1 ? 1 : pageNo;
        int size = pageSize < 1 ? 20 : Math.min(pageSize, 200);

        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        if (notBlank(keyword)) {
            where.append(" and (v.VERSIONID like ? or v.DEFID like ? or d.SUBJECT like ?"
                    + " or v.DESCRIPTION like ? or v.ACTDEFKEY like ?)");
            String like = "%" + keyword.trim() + "%";
            for (int i = 0; i < 5; i++) {
                args.add(like);
            }
        }
        if (notBlank(deployStatus)) {
            where.append(" and v.DEPLOYSTATUS = ?");
            args.add(deployStatus.trim());
        }
        if (notBlank(typeId)) {
            where.append(" and d.TYPEID = ?");
            args.add(typeId.trim());
        }

        String from = " from bpm_definition_version v left join bpm_definition d on d.DEFID = v.DEFID"
                + " left join bpm_definition_binding b on b.DEFID = v.DEFID"
                + " left join bpm_def_type t on t.TYPEID = d.TYPEID";
        Long totalRow = jdbc.queryForObject("select count(*)" + from + where, Long.class, args.toArray());
        long total = totalRow == null ? 0L : totalRow;

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((long) (p - 1) * size);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select v.VERSIONID versionId, v.VERSION version, v.DEFID defId, d.SUBJECT subject,"
                        + " d.TYPEID typeId, t.TYPENAME typeName,"
                        + " v.DESCRIPTION description, v.DEPLOYSTATUS deployStatus,"
                        + " v.DISABLESTATUS disableStatus,"

                        + " d.DISABLESTATUS definitionDisableStatus,"
                        + " DATE_FORMAT(v.CREATETIME,'%Y-%m-%d') createTime,"
                        + " DATE_FORMAT(v.UPDATETIME,'%Y-%m-%d') updateTime,"
                        + " v.UPDATEUSERID updateUserId, v.ACTDEFKEY actDefKey, v.ACTDEFID actDefId,"

                        + " case when v.VERSIONID = b.ACTIVE_VERSIONID then b.ACTIVE_VERSIONID else null end activeVersionId,"
                        + " coalesce(length(v.DEFXML),0) xmlBytes"
                        + from + where + " order by v.CREATETIME desc, v.VERSIONID desc limit ? offset ?",
                pageArgs.toArray());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", rows);
        data.put("pageNo", p);
        data.put("pageSize", size);
        data.put("total", total);
        data.put("pages", total == 0 ? 0 : (total + size - 1) / size);
        return CodeEnvelope.success(data).toMap();
    }

    @GetMapping(value = "/definitions/{versionId}/xml", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> definitionXml(@PathVariable String versionId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select v.VERSIONID versionId, v.VERSION version, v.DEFID defId, d.SUBJECT subject,"
                        + " v.DESCRIPTION description, v.DEPLOYSTATUS deployStatus,"
                        + " v.DISABLESTATUS disableStatus,"
                        + " DATE_FORMAT(v.UPDATETIME,'%Y-%m-%d') updateTime,"
                        + " v.ACTDEFID actDefId, v.DEFXML xml"
                        + " from bpm_definition_version v left join bpm_definition d on d.DEFID = v.DEFID"
                        + " where v.VERSIONID = ?", versionId);
        if (rows.isEmpty()) {
            return CodeEnvelope.failed("流程定义不存在：" + versionId).toMap();
        }
        Map<String, Object> row = new LinkedHashMap<>(rows.get(0));
        Object xml = row.get("xml");
        if (xml == null || String.valueOf(xml).isBlank()) {
            return CodeEnvelope.failed("流程定义 " + versionId + " 的 DEFXML 为空（未部署或仅有草稿）").toMap();
        }

        String rawXml = String.valueOf(xml);
        if (!BpmDiagramSupport.hasDiagram(rawXml)) {
            rawXml = BpmDiagramSupport.ensureDiagram(
                    BpmDiagramSupport.ensureNamespaces(rawXml));
            row.put("diagramGenerated", true);
        }
        row.put("xml", rawXml);
        row.put("xmlBytes", String.valueOf(xml).getBytes(StandardCharsets.UTF_8).length);
        return CodeEnvelope.success(row).toMap();
    }

    @PostMapping(value = "/definitions/{versionId}/xml", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> saveDefinitionXml(@PathVariable String versionId,
                                                 @RequestBody(required = false) Map<String, Object> body,
                                                 HttpServletRequest request) {
        Object raw = body == null ? null : body.get("xml");
        String xml = raw == null ? null : String.valueOf(raw);
        if (xml == null || xml.isBlank()) {
            return CodeEnvelope.failed("xml 不能为空").toMap();
        }

        List<Map<String, Object>> rows = jdbc.queryForList(
                "select ACTDEFID actDefId, DEPLOYSTATUS deployStatus, DISABLESTATUS disableStatus,"
                        + " sha2(DEFXML, 256) xmlHash from bpm_definition_version"
                        + " where VERSIONID = ?", versionId);
        if (rows.isEmpty()) {
            return CodeEnvelope.failed("流程定义不存在：" + versionId).toMap();
        }
        String actDefId = str(rows.get(0).get("actDefId"));
        String deployStatus = str(rows.get(0).get("deployStatus"));
        String disableStatus = str(rows.get(0).get("disableStatus"));

        if ("0".equals(disableStatus)) {
            return CodeEnvelope.failed(
                    "该版本已停用（DISABLESTATUS=0），不能保存流程图。"
                            + "老系统语义：停用只影响「能否启动新实例」，与编辑无关；"
                            + "如需修改请先启用该版本。").toMap();
        }
        boolean deployed = "1".equals(deployStatus);
        boolean forced = Boolean.TRUE.equals(body == null ? null : body.get("force"));
        if (deployed && !forced) {

            return CodeEnvelope.failed(
                    "该版本已部署（DEPLOYSTATUS=1），默认只读。"
                            + "如确认要直接改线上定义，请传 force=true；"
                            + "更稳妥的做法是「另存新版本」再设为启动版本。").toMap();
        }

        String baseHash = body == null ? null : str(body.get("baseXmlHash"));
        String currentHash = str(rows.get(0).get("xmlHash"));
        if (notBlank(baseHash) && currentHash != null && !currentHash.equalsIgnoreCase(baseHash.trim())) {
            Map<String, Object> conflict = CodeEnvelope.failed(
                    "定义已被他人修改（当前哈希 " + currentHash.substring(0, Math.min(12, currentHash.length()))
                            + "…），请刷新后重试；如确认要覆盖，请不传 baseXmlHash 再保存").toMap();
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("currentXmlHash", currentHash);
            conflict.put("data", data);
            return conflict;
        }

        BpmnProcess parsed;
        try {
            parsed = BpmXmlGuard.check(xml, actDefId, versionId);
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
        int bytes = BpmXmlGuard.byteLength(xml);

        String userId = str(request.getAttribute("l3.user"));
        int n = jdbc.update("update bpm_definition_version set DEFXML = ?, UPDATETIME = curdate(),"
                + " UPDATEUSERID = ? where VERSIONID = ?", xml, userId, versionId);
        if (n <= 0) {
            return CodeEnvelope.failed("保存失败：影响行数为 0").toMap();
        }
        loader.evict(versionId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("versionId", versionId);
        data.put("xmlBytes", bytes);
        data.put("nodeCount", parsed.nodes().size());
        data.put("startId", parsed.startId());
        data.put("processName", parsed.name);
        List<String> warnings = new ArrayList<>(BpmnCapabilities.warnings(xml));
        if (deployed) {

            warnings.add("该版本已部署：老系统保存时重新部署到引擎（旧 procdef 保留，运行中实例不受影响）；"
                    + "本系统只更新库内定义并清解析缓存，运行中实例下次推进会按新定义继续，"
                    + "请确认改动不影响在跑的实例。");
        }
        data.put("warnings", warnings);

        data.put("xmlHash", sha256(xml));
        return CodeEnvelope.success(data).toMap();
    }

    @PostMapping(value = "/definitions", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> createDefinition(@RequestBody(required = false) Map<String, Object> body,
                                                HttpServletRequest request) {
        try {
            return CodeEnvelope.success(admin.createDefinition(body, currentUser(request))).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @PostMapping(value = "/definitions/{defId}/versions", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> createVersion(@PathVariable String defId,
                                             @RequestBody(required = false) Map<String, Object> body,
                                             HttpServletRequest request) {
        try {
            return CodeEnvelope.success(admin.createVersion(defId, body, currentUser(request))).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @PostMapping(value = "/definitions/{defId}/activate", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> activateVersion(@PathVariable String defId,
                                               @RequestBody(required = false) Map<String, Object> body,
                                               HttpServletRequest request) {
        Object vid = body == null ? null : body.get("versionId");
        if (vid == null || String.valueOf(vid).isBlank()) {
            return CodeEnvelope.failed("versionId 不能为空").toMap();
        }
        try {
            return CodeEnvelope.success(admin.activate(defId, String.valueOf(vid).trim(),
                    currentUser(request))).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @PatchMapping(value = "/definitions/{versionId}/status", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> setVersionStatus(@PathVariable String versionId,
                                                @RequestBody(required = false) Map<String, Object> body) {
        Object status = body == null ? null : body.get("disableStatus");
        try {
            return CodeEnvelope.success(admin.setStatus(versionId,
                    status == null ? null : String.valueOf(status))).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @PatchMapping(value = "/defs/{defId}/status", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> setDefinitionStatus(@PathVariable String defId,
                                                   @RequestBody(required = false) Map<String, Object> body) {
        Object status = body == null ? null : body.get("disableStatus");
        try {
            return CodeEnvelope.success(admin.setDefinitionStatus(defId,
                    status == null ? null : String.valueOf(status))).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @DeleteMapping(value = "/definitions/{versionId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> deleteVersion(@PathVariable String versionId) {
        try {
            return CodeEnvelope.success(admin.deleteVersion(versionId)).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @DeleteMapping(value = "/defs/{defId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> deleteDefinition(@PathVariable String defId) {
        try {
            return CodeEnvelope.success(admin.deleteDefinition(defId)).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @GetMapping(value = "/definitions/{versionId}/nodes", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> definitionNodes(@PathVariable String versionId) {
        BpmnProcess proc;
        try {
            proc = loader.byVersionId(versionId);
        } catch (RuntimeException e) {
            return CodeEnvelope.failed("流程定义不可解析：" + e.getMessage()).toMap();
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map.Entry<String, String> entry : proc.nodes().entrySet()) {
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("id", entry.getKey());
            node.put("type", entry.getValue());
            node.put("name", proc.nameOf(entry.getKey()));
            BpmnProcess.AssigneeRule rule = proc.assigneeOf(entry.getKey());
            if (rule != null) {
                Map<String, Object> a = new LinkedHashMap<>();
                a.put("type", rule.type);
                a.put("value", rule.value);
                node.put("assignee", a);
            } else {
                node.put("assignee", null);
            }

            BpmnProcess.CountersignRule cs = proc.countersignOf(entry.getKey());
            if (cs != null) {
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("mode", cs.mode);
                c.put("ratio", cs.ratio);
                c.put("type", cs.type);
                c.put("signers", cs.signers);
                c.put("required", cs.required());
                node.put("countersign", c);
            } else {
                node.put("countersign", null);
            }
            list.add(node);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", list);
        data.put("configured", proc.assignees().size());
        data.put("countersignConfigured", proc.countersigns().size());
        return CodeEnvelope.success(data).toMap();
    }

    @GetMapping(value = "/definitions/{versionId}/forms", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> definitionForms(@PathVariable String versionId) {
        List<Map<String, Object>> list = formBinding.formsOfVersion(versionId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", list);
        data.put("total", list.size());
        return CodeEnvelope.success(data).toMap();
    }

    @GetMapping(value = "/definitions/{versionId}/form-bindings", produces = MediaType.APPLICATION_JSON_VALUE)
    public FormBindingViews formBindings(@PathVariable String versionId) {
        List<FormBindingWriteService.BindingView> rows =
                new ArrayList<>(formBindingWrite.list(versionId).values());
        return new FormBindingViews(versionId, rows);
    }

    @PostMapping(value = "/definitions/{versionId}/form-bindings", produces = MediaType.APPLICATION_JSON_VALUE)
    public FormBindingViewSave saveFormBinding(@PathVariable String versionId,
                                               @RequestBody FormBindingSaveRequest body,
                                               HttpServletRequest request) {
        if (body == null || body.nodeId() == null || body.nodeId().isBlank()) {
            throw new IllegalArgumentException("nodeId 不能为空");
        }

        String operator = currentUser(request);
        var saved = formBindingWrite.save(versionId, body.nodeId(), body.formId(), operator);
        return new FormBindingViewSave(saved.versionId(), saved.nodeId(), saved.formId(),
                saved.updatedBy());
    }

    @DeleteMapping(value = "/definitions/{versionId}/form-bindings/{nodeId}",
            produces = MediaType.APPLICATION_JSON_VALUE)
    public FormBindingDeleted deleteFormBinding(@PathVariable String versionId,
                                                @PathVariable String nodeId) {
        formBindingWrite.delete(versionId, nodeId);
        return new FormBindingDeleted(versionId, nodeId, true);
    }

    public record FormBindingViews(String versionId,
                                   List<FormBindingWriteService.BindingView> bindings) {
    }

    public record FormBindingSaveRequest(String nodeId, String formId) {
    }

    public record FormBindingViewSave(String versionId, String nodeId, String formId,
                                      String updatedBy) {
    }

    public record FormBindingDeleted(String versionId, String nodeId, boolean deleted) {
    }

    @GetMapping(value = "/assignee-candidates", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> assigneeCandidates(@RequestParam String type,
                                                  @RequestParam(required = false) String keyword) {
        String kind = type == null ? "" : type.trim().toLowerCase();
        String like = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        List<Map<String, Object>> rows;
        if ("user".equals(kind)) {
            rows = jdbc.queryForList(
                    "select ID id, USERNAME username, REALNAME name from sys_user"
                            + " where USERNAME like ? or REALNAME like ? order by REALNAME limit 50", like, like);
        } else if ("group".equals(kind)) {
            rows = jdbc.queryForList(
                    "select ID id, GROUPNAME name, GROUPTYPE groupType from sys_group"
                            + " where GROUPNAME like ? order by GROUPNAME limit 50", like);
        } else {
            return CodeEnvelope.failed("type 只支持 user / group").toMap();
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", rows);
        return CodeEnvelope.success(data).toMap();
    }

    @GetMapping(value = "/capabilities", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> capabilities() {
        return CodeEnvelope.success(BpmnCapabilities.describe()).toMap();
    }

    @GetMapping(value = "/instances", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> instances(
            @RequestParam(required = false) String versionId,
            @RequestParam(defaultValue = "running") String status,
            @RequestParam(required = false) String startUserId,
            @RequestParam(required = false) String startFrom,
            @RequestParam(required = false) String startTo,
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "20") int pageSize) {
        int p = pageNo < 1 ? 1 : pageNo;
        int size = pageSize < 1 ? 20 : Math.min(pageSize, 200);

        List<String> procDefIds = null;
        if (notBlank(versionId)) {
            procDefIds = loader.procDefIdsOfDefinition(versionId);
            if (procDefIds.isEmpty()) {
                return CodeEnvelope.failed("流程定义不存在，或该定义下没有已登记的 ACTDEFID：" + versionId).toMap();
            }
        }

        StringBuilder whereBuf = new StringBuilder(" where 1=1");
        List<Object> argList = new ArrayList<>();
        String st = status == null ? "running" : status.trim().toLowerCase();
        if ("running".equals(st)) {
            whereBuf.append(" and p.END_TIME_ is null");
        } else if ("finished".equals(st)) {
            whereBuf.append(" and p.END_TIME_ is not null");
        }
        if (notBlank(startUserId)) {
            whereBuf.append(" and p.START_USER_ID_ = ?");
            argList.add(startUserId.trim());
        }
        if (notBlank(startFrom)) {
            whereBuf.append(" and p.START_TIME_ >= ?");
            argList.add(startFrom.trim() + " 00:00:00");
        }
        if (notBlank(startTo)) {
            whereBuf.append(" and p.START_TIME_ <= ?");
            argList.add(startTo.trim() + " 23:59:59");
        }
        if (procDefIds != null) {
            whereBuf.append(" and p.PROC_DEF_ID_ in (").append(placeholders(procDefIds.size())).append(')');
            argList.addAll(procDefIds);
        }
        String where = whereBuf.toString();
        Object[] args = argList.toArray();

        long total = taskQueries.countInstances(where, args);

        List<Object> pageArgs = new ArrayList<>(Arrays.asList(args));
        pageArgs.add(size);
        pageArgs.add((long) (p - 1) * size);
        List<Map<String, Object>> list = taskQueries.instancePage(where, pageArgs.toArray());

        if (!"finished".equals(st)) {
            enrichCurrentActivity(list);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", list);
        data.put("pageNo", p);
        data.put("pageSize", size);
        data.put("total", total);
        data.put("pages", total == 0 ? 0 : (total + size - 1) / size);
        return CodeEnvelope.success(data).toMap();
    }

    @GetMapping(value = "/instances/{processInstanceId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> instanceDetail(@PathVariable String processInstanceId) {
        try {
            return CodeEnvelope.success(instanceAdmin.detail(processInstanceId)).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @PostMapping(value = "/instances/{processInstanceId}/terminate", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> terminateInstance(@PathVariable String processInstanceId,
                                                 @RequestBody(required = false) Map<String, Object> body,
                                                 HttpServletRequest request) {
        Object reason = body == null ? null : body.get("reason");
        try {
            return CodeEnvelope.success(instanceAdmin.terminate(processInstanceId,
                    reason == null ? null : String.valueOf(reason), currentUser(request))).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @PostMapping(value = "/instances/{processInstanceId}/suspend", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> suspendInstance(@PathVariable String processInstanceId, HttpServletRequest request) {
        try {
            return CodeEnvelope.success(instanceAdmin.setSuspended(processInstanceId, true,
                    currentUser(request))).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @PostMapping(value = "/instances/{processInstanceId}/resume", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> resumeInstance(@PathVariable String processInstanceId, HttpServletRequest request) {
        try {
            return CodeEnvelope.success(instanceAdmin.setSuspended(processInstanceId, false,
                    currentUser(request))).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    private void enrichCurrentActivity(List<Map<String, Object>> list) {
        if (list.isEmpty()) {
            return;
        }
        List<String> ids = new ArrayList<>();
        for (Map<String, Object> r : list) {
            ids.add(str(r.get("processInstanceId")));
        }
        String in = placeholders(ids.size());

        Map<String, List<String>> actsByInst = new HashMap<>();
        for (Map<String, Object> r : taskQueries.currentActsOfInstances(ids)) {
            String pid = str(r.get("procInstId"));
            String act = str(r.get("actId"));
            if (act == null) {
                continue;
            }
            List<String> acts = actsByInst.computeIfAbsent(pid, k -> new ArrayList<>());
            if (!acts.contains(act)) {
                acts.add(act);
            }
        }
        Map<String, List<Map<String, Object>>> tasksByInst = new HashMap<>();
        for (Map<String, Object> r : taskQueries.tasksOfInstances(ids)) {
            tasksByInst.computeIfAbsent(str(r.get("procInstId")), k -> new ArrayList<>()).add(r);
        }
        for (Map<String, Object> r : list) {
            String id = str(r.get("processInstanceId"));
            List<String> acts = actsByInst.getOrDefault(id, List.of());
            List<Map<String, Object>> ts = tasksByInst.getOrDefault(id, List.of());
            Map<String, Object> first = ts.isEmpty() ? null : ts.get(0);

            r.put("currentActIds", acts);
            r.put("currentActId", acts.isEmpty() ? null : acts.get(0));
            r.put("tasks", ts);
            r.put("taskId", first == null ? null : first.get("taskId"));
            r.put("taskName", first == null ? null : first.get("taskName"));
            r.put("taskDefKey", first == null ? null : first.get("taskDefKey"));
            r.put("assignee", first == null ? null : first.get("assignee"));
            r.put("taskCreateTime", first == null ? null : first.get("createTime"));
        }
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

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String currentUser(HttpServletRequest request) {
        Object v = request == null ? null : request.getAttribute("l3.user");
        return v == null ? null : String.valueOf(v);
    }

    private static String sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前 JDK 不支持 SHA-256", e);
        }
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
