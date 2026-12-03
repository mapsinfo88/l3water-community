package com.l3water.bpmadapter.engine;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BpmDefinitionLoader {

    private final JdbcTemplate jdbc;
    private final Map<String, BpmnProcess> byVersionId = new ConcurrentHashMap<>();
    private final Map<String, BpmnProcess> byProcDefId = new ConcurrentHashMap<>();

    public BpmDefinitionLoader(JdbcTemplate bpmJdbcTemplate) {
        this.jdbc = bpmJdbcTemplate;
    }

    public BpmnProcess byVersionId(String versionId) {
        if (versionId == null || versionId.isBlank()) {
            throw new IllegalArgumentException("versionId 为空");
        }
        String key = versionId.trim();
        return byVersionId.computeIfAbsent(key, k -> {
            Map<String, Object> row = jdbc.queryForMap(
                    "select DEFXML, ACTDEFID, ACTDEFKEY from bpm_definition_version where VERSIONID = ?", k);
            String xml = String.valueOf(row.get("DEFXML"));
            BpmnProcess p = BpmnProcess.parse(xml, str(row.get("ACTDEFID")), k);
            byProcDefId.putIfAbsent(p.procDefId, p);
            return p;
        });
    }

    public String resolveForStart(String versionId) {
        if (versionId == null || versionId.isBlank()) {
            throw new IllegalStateException("versionId 为空，无法启动流程");
        }
        String key = versionId.trim();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select VERSIONID, DEFID, DEPLOYSTATUS, DISABLESTATUS from bpm_definition_version where VERSIONID = ?",
                key);
        if (rows.isEmpty()) {
            throw new IllegalStateException("流程定义不存在：" + key);
        }
        Map<String, Object> row = rows.get(0);
        String defId = str(row.get("DEFID"));

        if (defId != null && !defId.isBlank()) {
            List<String> defStatus = jdbc.query(
                    "select DISABLESTATUS from bpm_definition where DEFID = ?",
                    (rs, i) -> rs.getString(1), defId);
            if (!defStatus.isEmpty() && "0".equals(defStatus.get(0))) {
                throw new IllegalStateException("流程定义已停用，无法启动新实例：" + defId);
            }
            List<Map<String, Object>> bound = jdbc.queryForList(
                    "select v.VERSIONID, v.DEPLOYSTATUS, v.DISABLESTATUS from bpm_definition_binding b"
                            + " join bpm_definition_version v on v.VERSIONID = b.ACTIVE_VERSIONID"
                            + " where b.DEFID = ?", defId);
            if (!bound.isEmpty()) {
                Map<String, Object> active = bound.get(0);
                if (isRunnable(active)) {
                    return str(active.get("VERSIONID"));
                }
                throw new IllegalStateException("当前启动版本未部署或已停用，无法启动新实例："
                        + str(active.get("VERSIONID")) + "（请启用该版本，或把其它版本设为启动版本）");
            }
        }

        if (isRunnable(row)) {
            return key;
        }

        if (defId != null && !defId.isBlank()) {
            List<String> latest = jdbc.query(
                    "select VERSIONID from bpm_definition_version"
                            + " where DEFID = ? and DEPLOYSTATUS = '1' and DISABLESTATUS = '1'"
                            + " order by cast(VERSION as unsigned) desc, VERSIONID desc limit 1",
                    (rs, i) -> rs.getString(1), defId);
            if (!latest.isEmpty()) {
                return latest.get(0);
            }
        }
        throw new IllegalStateException("流程定义未部署或已停用，无法启动：" + key);
    }

    public List<String> procDefIdsOfDefinition(String versionId) {
        if (versionId == null || versionId.isBlank()) {
            return List.of();
        }
        List<String> defIds = jdbc.query(
                "select DEFID from bpm_definition_version where VERSIONID = ?",
                (rs, i) -> rs.getString(1), versionId.trim());
        if (defIds.isEmpty() || defIds.get(0) == null || defIds.get(0).isBlank()) {
            return List.of();
        }
        return jdbc.query(
                "select ACTDEFID from bpm_definition_version"
                        + " where DEFID = ? and ACTDEFID is not null and ACTDEFID <> ''",
                (rs, i) -> rs.getString(1), defIds.get(0));
    }

    public BpmnProcess byProcDefId(String procDefId) {
        if (procDefId == null || procDefId.isBlank()) {
            throw new IllegalArgumentException("procDefId 为空");
        }
        BpmnProcess cached = byProcDefId.get(procDefId);
        if (cached != null) {
            return cached;
        }
        String versionId = jdbc.query(
                "select VERSIONID from bpm_definition_version where ACTDEFID = ?",
                rs -> rs.next() ? rs.getString(1) : null, procDefId);
        if (versionId == null) {
            throw new IllegalStateException("未找到流程定义: ACTDEFID=" + procDefId);
        }
        return byVersionId(versionId);
    }

    public void evict(String versionId) {
        if (versionId == null || versionId.isBlank()) {
            return;
        }
        String key = versionId.trim();
        byProcDefId.entrySet().removeIf(e -> key.equals(e.getValue().versionId));
        byVersionId.remove(key);
    }

    private static boolean isRunnable(Map<String, Object> row) {
        String deploy = str(row.get("DEPLOYSTATUS"));
        String disable = str(row.get("DISABLESTATUS"));
        return "1".equals(deploy) && !"0".equals(disable);
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
