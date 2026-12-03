package com.l3water.bpmadapter.admin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.l3water.act.ActRuntimeStore;
import com.l3water.bpmadapter.engine.BpmDefinitionLoader;
import com.l3water.bpmadapter.engine.BpmDiagramSupport;
import com.l3water.bpmadapter.engine.BpmXmlGuard;
import com.l3water.bpmadapter.engine.BpmnProcess;

@Service
public class BpmDefinitionAdminService {

    private final JdbcTemplate jdbc;
    private final BpmDefinitionLoader loader;

    private final ActRuntimeStore act;

    public BpmDefinitionAdminService(@Qualifier("bpmJdbcTemplate") JdbcTemplate jdbc,
                                     BpmDefinitionLoader loader) {
        this.jdbc = jdbc;
        this.loader = loader;
        this.act = new ActRuntimeStore(jdbc);
    }

    @Transactional
    public Map<String, Object> createDefinition(Map<String, Object> body, String userId) {
        String subject = trimToNull(body == null ? null : body.get("subject"));
        if (subject == null) {
            throw new IllegalArgumentException("流程名称不能为空");
        }
        if (subject.length() > 50) {
            throw new IllegalArgumentException("流程名称最多 50 个字符（库列 SUBJECT varchar(50)）");
        }
        String description = trimToNull(body.get("description"));
        if (description != null && description.length() > 1000) {
            throw new IllegalArgumentException("描述最多 1000 个字符");
        }
        String typeId = trimToNull(body.get("typeId"));
        if (typeId != null) {
            Integer n = jdbc.queryForObject("select count(*) from bpm_def_type where TYPEID = ?",
                    Integer.class, typeId);
            if (n == null || n == 0) {
                throw new IllegalArgumentException("流程分类不存在：" + typeId);
            }
        }

        String defId = "def" + hex8() + "-" + UUID.randomUUID();
        String versionId = UUID.randomUUID().toString();
        String actDefId = UUID.randomUUID().toString();
        String actDefKey = "actdef-" + UUID.randomUUID();

        String xml = trimToNull(body.get("xml"));
        if (xml == null) {
            xml = minimalTemplate(subject, defId);
        }
        BpmProcessCheck checked = check(xml, actDefId, versionId);

        jdbc.update("insert into bpm_definition (DEFID, TYPEID, SUBJECT, DESCRIPTION, DISABLESTATUS, MAXVERSION)"
                        + " values (?,?,?,?, '1', 1)",
                defId, typeId, subject, description);

        jdbc.update("insert into bpm_definition_version (VERSIONID, VERSION, DEFID, DESCRIPTION, DEPLOYSTATUS,"
                        + " DEFXML, ACTDEFKEY, ACTDEFID, ACTDEPLOYID, CREATETIME, UPDATETIME, CREATEUSERID, UPDATEUSERID,"
                        + " DISABLESTATUS) values (?, '1', ?, ?, '0', ?, ?, ?, '', curdate(), curdate(), ?, ?, '1')",
                versionId, defId, description, xml, actDefKey, actDefId, userId, userId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("defId", defId);
        data.put("versionId", versionId);
        data.put("version", "1");
        data.put("actDefId", actDefId);
        data.put("xmlBytes", checked.bytes);
        return data;
    }

    @Transactional
    public Map<String, Object> createVersion(String defId, Map<String, Object> body, String userId) {
        List<Map<String, Object>> defs = jdbc.queryForList(
                "select SUBJECT, MAXVERSION from bpm_definition where DEFID = ?", defId);
        if (defs.isEmpty()) {
            throw new IllegalArgumentException("流程定义不存在：" + defId);
        }
        String subject = str(defs.get(0).get("SUBJECT"));

        String sourceVersionId = trimToNull(body == null ? null : body.get("sourceVersionId"));
        String xml = trimToNull(body == null ? null : body.get("xml"));
        if (xml == null && sourceVersionId != null) {
            List<Map<String, Object>> src = jdbc.queryForList(
                    "select DEFXML from bpm_definition_version where VERSIONID = ? and DEFID = ?",
                    sourceVersionId, defId);
            if (src.isEmpty()) {
                throw new IllegalArgumentException("源版本不存在或不属于该定义：" + sourceVersionId);
            }
            xml = trimToNull(src.get(0).get("DEFXML"));
            if (xml == null) {
                throw new IllegalArgumentException("源版本 DEFXML 为空，无法复制：" + sourceVersionId);
            }
        }
        if (xml == null) {
            List<String> latest = jdbc.query(
                    "select DEFXML from bpm_definition_version where DEFID = ? and DEFXML is not null"
                            + " and length(DEFXML) > 0 order by cast(VERSION as unsigned) desc, VERSIONID desc limit 1",
                    (rs, i) -> rs.getString(1), defId);
            xml = latest.isEmpty() ? minimalTemplate(subject, defId) : latest.get(0);
        }

        String versionId = UUID.randomUUID().toString();
        String actDefId = UUID.randomUUID().toString();
        String actDefKey = "actdef-" + UUID.randomUUID();
        BpmProcessCheck checked = check(xml, actDefId, versionId);

        jdbc.update("update bpm_definition set MAXVERSION = coalesce(MAXVERSION, 0) + 1 where DEFID = ?", defId);
        Long max = jdbc.queryForObject("select MAXVERSION from bpm_definition where DEFID = ?", Long.class, defId);
        String version = String.valueOf(max == null ? 1L : max);

        jdbc.update("insert into bpm_definition_version (VERSIONID, VERSION, DEFID, DESCRIPTION, DEPLOYSTATUS,"
                        + " DEFXML, ACTDEFKEY, ACTDEFID, ACTDEPLOYID, CREATETIME, UPDATETIME, CREATEUSERID, UPDATEUSERID,"
                        + " DISABLESTATUS) values (?, ?, ?, null, '0', ?, ?, ?, '', curdate(), curdate(), ?, ?, '1')",
                versionId, version, defId, xml, actDefKey, actDefId, userId, userId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("defId", defId);
        data.put("versionId", versionId);
        data.put("version", version);
        data.put("actDefId", actDefId);
        data.put("xmlBytes", checked.bytes);
        return data;
    }

    @Transactional
    public Map<String, Object> activate(String defId, String versionId, String userId) {
        Map<String, Object> v = requireVersion(versionId);
        if (!defId.equals(str(v.get("DEFID")))) {
            throw new IllegalArgumentException("版本 " + versionId + " 不属于该流程定义 " + defId);
        }
        if (!"1".equals(str(v.get("DISABLESTATUS")))) {
            throw new IllegalArgumentException("该版本已停用，请先启用再设为启动版本：" + versionId);
        }
        String xml = str(v.get("DEFXML"));
        if (xml == null || xml.isBlank()) {
            throw new IllegalArgumentException("该版本 DEFXML 为空，不能设为启动版本：" + versionId);
        }

        check(xml, str(v.get("ACTDEFID")), versionId);

        String previous = null;
        List<String> bound = jdbc.query(
                "select ACTIVE_VERSIONID from bpm_definition_binding where DEFID = ?",
                (rs, i) -> rs.getString(1), defId);
        if (!bound.isEmpty()) {
            previous = bound.get(0);
        }
        upsertBinding(defId, versionId, userId);
        jdbc.update("update bpm_definition_version set DEPLOYSTATUS = '1' where VERSIONID = ?", versionId);

        jdbc.update("insert into bpm_version_deploy_log (ID, VERSIONID, ACTDEPLOYID, DEPLOYTIME,"
                        + " DEPLOYUSER, DEPLOYTYPE, PREVIOUS_VERSIONID)"
                        + " values (?, ?, '', now(), ?, 'ACTIVATE', ?)",
                UUID.randomUUID().toString(), versionId, userId, previous);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("defId", defId);
        data.put("versionId", versionId);
        data.put("previousVersionId", previous);
        return data;
    }

    @Transactional
    public Map<String, Object> setStatus(String versionId, String disableStatus) {
        String status = trimToNull(disableStatus);
        if (!"0".equals(status) && !"1".equals(status)) {
            throw new IllegalArgumentException("disableStatus 只能是 0（停用）或 1（启用）");
        }
        Map<String, Object> v = requireVersion(versionId);
        jdbc.update("update bpm_definition_version set DISABLESTATUS = ? where VERSIONID = ?", status, versionId);

        List<String> warnings = new ArrayList<>();
        if ("0".equals(status)) {

            Integer bound = jdbc.queryForObject(
                    "select count(*) from bpm_definition_binding where ACTIVE_VERSIONID = ?",
                    Integer.class, versionId);
            if (bound != null && bound > 0) {
                warnings.add("该版本是当前启动版本，停用后该定义将无法启动新实例"
                        + "（运行中实例与历史数据不受影响），重新启用即恢复");
            }
        } else if ("1".equals(status)) {

            jdbc.update("update bpm_definition set DISABLESTATUS = '1' where DEFID = ?",
                    str(v.get("DEFID")));
            Object xml = v.get("DEFXML");
            if (xml == null || String.valueOf(xml).isBlank()) {
                warnings.add("该版本 DEFXML 为空，启用后仍无法启动，请先补 XML");
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("versionId", versionId);
        data.put("disableStatus", status);
        data.put("warnings", warnings);
        return data;
    }

    @Transactional
    public Map<String, Object> setDefinitionStatus(String defId, String disableStatus) {
        String status = trimToNull(disableStatus);
        if (!"0".equals(status) && !"1".equals(status)) {
            throw new IllegalArgumentException("disableStatus 只能是 0（停用）或 1（启用）");
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select DEFID, SUBJECT, DISABLESTATUS from bpm_definition where DEFID = ?", defId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("流程定义不存在：" + defId);
        }

        jdbc.update("update bpm_definition set DISABLESTATUS = ? where DEFID = ?", status, defId);

        List<String> warnings = new ArrayList<>();
        int affectedVersions = 0;
        if ("0".equals(status)) {

            affectedVersions = jdbc.update(
                    "update bpm_definition_version set DISABLESTATUS = '0' where DEFID = ?", defId);
            Integer running = act.runningTasksOfDefinition(defId);
            if (running != null && running > 0) {
                warnings.add("已连带停用 " + affectedVersions + " 个版本；该定义还有 " + running
                        + " 个运行中任务，不受影响但不能再启动新实例");
            }
        } else {

            affectedVersions = jdbc.update(
                    "update bpm_definition_version set DISABLESTATUS = '1' where DEFID = ?", defId);
            warnings.add("已启用定义并连带启用 " + affectedVersions + " 个版本");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("defId", defId);
        data.put("disableStatus", status);
        data.put("affectedVersions", affectedVersions);
        data.put("warnings", warnings);
        return data;
    }

    @Transactional
    public Map<String, Object> deleteVersion(String versionId) {
        Map<String, Object> v = requireVersion(versionId);
        if ("1".equals(str(v.get("DEPLOYSTATUS")))) {

            throw new IllegalArgumentException(
                    "已部署版本不能删除（DEPLOYSTATUS=1）。删除会断掉历史实例的定义关联，"
                            + "这是有意保护。若目的是「下线这个流程」，请用「停用」——"
                            + "停用后不能再启动新实例，运行中实例与历史数据都不受影响。");
        }
        Integer bound = jdbc.queryForObject(
                "select count(*) from bpm_definition_binding where ACTIVE_VERSIONID = ?",
                Integer.class, versionId);
        if (bound != null && bound > 0) {
            throw new IllegalArgumentException("该版本是当前启动版本，请先把其它版本设为启动版本");
        }
        String actDefId = str(v.get("ACTDEFID"));
        if (actDefId != null && !actDefId.isBlank()) {
            Integer used = act.historyInstancesOfProcDef(actDefId);
            if (used != null && used > 0) {
                throw new IllegalArgumentException("该版本已有 " + used + " 个历史实例，删除会断历史，已拒绝");
            }
        }
        jdbc.update("delete from bpm_definition_version where VERSIONID = ?", versionId);
        loader.evict(versionId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("versionId", versionId);
        data.put("deleted", true);
        return data;
    }

    @Transactional
    public Map<String, Object> deleteDefinition(String defId) {
        if (defId == null || defId.isBlank()) {
            throw new IllegalArgumentException("defId 不能为空");
        }
        List<Map<String, Object>> defs = jdbc.queryForList(
                "select DEFID defId, SUBJECT subject, DISABLESTATUS defDisableStatus"
                        + " from bpm_definition where DEFID = ?", defId);
        if (defs.isEmpty()) {
            throw new IllegalArgumentException("流程定义不存在：" + defId);
        }
        String subject = str(defs.get(0).get("subject"));
        String defDisableStatus = str(defs.get(0).get("defDisableStatus"));

        List<Map<String, Object>> versions = jdbc.queryForList(
                "select VERSIONID versionId, VERSION version, ACTDEFID actDefId, DEPLOYSTATUS deployStatus"
                        + " from bpm_definition_version where DEFID = ?", defId);

        Integer activeBound = jdbc.queryForObject(
                "select count(*) from bpm_definition_binding where DEFID = ?", Integer.class, defId);
        if (activeBound != null && activeBound > 0 && !"0".equals(defDisableStatus)) {
            throw new IllegalArgumentException(
                    "该流程仍在启用中且是启动版本（bpm_definition_binding 有绑定），不能删除。"
                            + "请先「停用流程」下线，再回来删除。");
        }

        int runningTotal = 0;
        int historyTotal = 0;
        for (Map<String, Object> v : versions) {
            String actDefId = str(v.get("actDefId"));
            if (actDefId == null || actDefId.isBlank()) {
                continue;
            }
            Integer running = act.runningTasksOfProcDef(actDefId);
            Integer history = act.historyInstancesOfProcDef(actDefId);
            runningTotal += running == null ? 0 : running;
            historyTotal += history == null ? 0 : history;
        }
        if (runningTotal > 0) {
            throw new IllegalArgumentException(
                    "该定义还有 " + runningTotal + " 个运行中任务，不能删除。"
                            + "请先在「任务中心」办结或终止这些实例，或改用「停用」下线。");
        }
        if (historyTotal > 0) {
            throw new IllegalArgumentException(
                    "该定义已有 " + historyTotal + " 个历史实例，删除会断掉历史记录与定义的关联，已拒绝。"
                            + "若只是不想再发起，请用「停用」。");
        }

        int bindings = jdbc.update("delete from bpm_definition_binding where DEFID = ?", defId);
        int deletedVersions = jdbc.update("delete from bpm_definition_version where DEFID = ?", defId);
        jdbc.update("delete from bpm_definition where DEFID = ?", defId);
        for (Map<String, Object> v : versions) {
            String versionId = str(v.get("versionId"));
            if (versionId != null && !versionId.isBlank()) {
                loader.evict(versionId);
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("defId", defId);
        data.put("subject", subject);
        data.put("deletedVersions", deletedVersions);
        data.put("deletedBindings", bindings);
        data.put("deleted", true);
        return data;
    }

    private Map<String, Object> requireVersion(String versionId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select VERSIONID, VERSION, DEFID, DEPLOYSTATUS, DISABLESTATUS, ACTDEFID, DEFXML"
                        + " from bpm_definition_version where VERSIONID = ?", versionId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("流程版本不存在：" + versionId);
        }
        return rows.get(0);
    }

    private void upsertBinding(String defId, String versionId, String userId) {
        jdbc.update("insert into bpm_definition_binding (DEFID, ACTIVE_VERSIONID, UPDATED_AT, UPDATED_BY)"
                        + " values (?, ?, now(), ?)"
                        + " on duplicate key update ACTIVE_VERSIONID = values(ACTIVE_VERSIONID),"
                        + " UPDATED_AT = values(UPDATED_AT), UPDATED_BY = values(UPDATED_BY)",
                defId, versionId, userId);
    }

    private BpmProcessCheck check(String xml, String actDefId, String versionId) {
        BpmnProcess parsed = BpmXmlGuard.check(xml, actDefId, versionId);
        return new BpmProcessCheck(parsed, BpmXmlGuard.byteLength(xml));
    }

    private String minimalTemplate(String subject, String defId) {
        String procId = "proc_" + hex8();

        String skeleton = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\""
                + " targetNamespace=\"http://l3water.local/bpm\" id=\"Definitions_" + procId + "\">\n"
                + "  <bpmn:process id=\"" + procId + "\" name=\"" + xmlEscape(subject) + "\" isExecutable=\"true\">\n"
                + "    <bpmn:startEvent id=\"start_1\" name=\"开始\"/>\n"
                + "    <bpmn:userTask id=\"task_1\" name=\"办理\"/>\n"
                + "    <bpmn:endEvent id=\"end_1\" name=\"结束\"/>\n"
                + "    <bpmn:sequenceFlow id=\"flow_1\" sourceRef=\"start_1\" targetRef=\"task_1\"/>\n"
                + "    <bpmn:sequenceFlow id=\"flow_2\" sourceRef=\"task_1\" targetRef=\"end_1\"/>\n"
                + "  </bpmn:process>\n"
                + "</bpmn:definitions>\n";
        return BpmDiagramSupport.ensureDiagram(BpmDiagramSupport.ensureNamespaces(skeleton));
    }

    private static String xmlEscape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    private static String hex8() {
        return String.format("%08x", (int) (System.nanoTime() & 0xffffffffL));
    }

    private static String trimToNull(Object o) {
        if (o == null) {
            return null;
        }
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? null : s;
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private record BpmProcessCheck(BpmnProcess parsed, int bytes) {
    }
}
