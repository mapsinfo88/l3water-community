package com.l3water.bpmadapter.admin;

import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.Map;
import com.l3water.bpmadapter.SchemaMetadata;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class FormBindingWriteService {

    private final JdbcTemplate jdbc;

    public FormBindingWriteService(@Qualifier("bpmJdbcTemplate") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private void requireTable() throws Exception {
        try (Connection connection = jdbc.getDataSource().getConnection()) {
            SchemaMetadata.requireTable(connection, "l3_form_binding",
                    "缺少 l3_form_binding；请按 db/migration/0.1.0-m0 执行手工增量，服务不会自动建表");
        }
    }

    private void requireTableOrThrow() {
        try {
            requireTable();
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("无法校验 l3_form_binding；服务不会自动建表", e);
        }
    }

    public Map<String, BindingView> list(String versionId) {
        requireTableOrThrow();
        Map<String, BindingView> out = new LinkedHashMap<>();
        jdbc.query("select NODEID, FORM_ID, UPDATED_AT, UPDATED_BY from l3_form_binding"
                        + " where VERSIONID = ? order by NODEID",
                rs -> {
                    out.put(rs.getString("NODEID"), new BindingView(
                            versionId,
                            rs.getString("NODEID"),
                            rs.getString("FORM_ID"),
                            rs.getString("UPDATED_AT"),
                            rs.getString("UPDATED_BY")));
                }, versionId);
        return out;
    }

    public BindingView save(String versionId, String nodeId, String formId, String operator) {
        if (versionId == null || versionId.isBlank()
                || nodeId == null || nodeId.isBlank()) {
            throw new IllegalArgumentException("versionId 与 nodeId 不能为空");
        }
        requireTableOrThrow();
        String id = versionId + "::" + nodeId;
        if (id.length() > 64) {

            id = versionId.substring(0, Math.min(20, versionId.length())) + "::"
                    + Integer.toHexString((versionId + "::" + nodeId).hashCode());
        }
        String cleanForm = formId == null ? "" : formId.trim();
        jdbc.update("insert into l3_form_binding (ID, VERSIONID, NODEID, FORM_ID, UPDATED_AT, UPDATED_BY)"
                        + " values (?,?,?,?,NOW(),?)"
                        + " on duplicate key update FORM_ID = VALUES(FORM_ID),"
                        + " UPDATED_AT = NOW(), UPDATED_BY = VALUES(UPDATED_BY)",
                id, versionId, nodeId, cleanForm, operator);
        return new BindingView(versionId, nodeId, cleanForm, null, operator);
    }

    public void delete(String versionId, String nodeId) {
        requireTableOrThrow();
        jdbc.update("delete from l3_form_binding where VERSIONID = ? and NODEID = ?",
                versionId, nodeId);
    }

    public record BindingView(String versionId, String nodeId, String formId,
                              String updatedAt, String updatedBy) {
    }
}
