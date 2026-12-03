package com.l3water.bpmadapter.admin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.l3water.metadata.form.FieldSchemaProvider;
import com.l3water.metadata.form.LegacyFormUrlIndex;

@Service
public class BpmFormBindingService {

    private final JdbcTemplate jdbc;
    private final FieldSchemaProvider schemaProvider;
    private final LegacyFormUrlIndex urlIndex;

    @Autowired
    public BpmFormBindingService(@Qualifier("bpmJdbcTemplate") JdbcTemplate jdbc,
                                 ObjectProvider<FieldSchemaProvider> schemaProvider) {
        this.jdbc = jdbc;

        this.schemaProvider = schemaProvider.getIfAvailable();

        this.urlIndex = LegacyFormUrlIndex.fromClasspath();
    }

    public BpmFormBindingService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.schemaProvider = null;
        this.urlIndex = new LegacyFormUrlIndex(java.util.Map.of());
    }

    public List<Map<String, Object>> formsOfVersion(String versionId) {
        if (versionId == null || versionId.isBlank()) {
            return List.of();
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select NODEID nodeId, NODENAME nodeName, FORMTYPE formType,"
                        + " STARTFORMURL startFormUrl, HANDLEFORMURL handleFormUrl"
                        + " from bpm_eform_set where PROCESSDEF_VERSIONID = ?"
                        + " order by NODEORDER, NODEID",
                versionId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : rows) {

            if (FormBindingEnricher.NO_FORM.equals(str(row.get("formType")))) {
                continue;
            }
            String start = blankToNull(str(row.get("startFormUrl")));
            String handle = blankToNull(str(row.get("handleFormUrl")));
            String legacy = handle != null ? handle : start;
            if (legacy != null) {
                row = new LinkedHashMap<>(row);
                row.put("legacyUrl", legacy);
            }

            Map<String, Object> enriched = FormBindingEnricher.enrich(row, schemaProvider, urlIndex);
            if (legacy == null && !FormBindingEnricher.prefersSchema(enriched)) {
                continue;
            }
            out.add(enriched);
        }
        return out;
    }

    public Map<String, Object> formOfTask(String procDefId, String taskDefKey) {
        if (procDefId == null || procDefId.isBlank()
                || taskDefKey == null || taskDefKey.isBlank()) {
            return null;
        }
        List<Map<String, Object>> versions = jdbc.queryForList(
                "select VERSIONID from bpm_definition_version where ACTDEFID = ?", procDefId);
        if (versions.isEmpty()) {
            return null;
        }
        for (Map<String, Object> v : versions) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "select NODEID nodeId, NODENAME nodeName, FORMTYPE formType,"
                            + " STARTFORMURL startFormUrl, HANDLEFORMURL handleFormUrl"
                            + " from bpm_eform_set"
                            + " where PROCESSDEF_VERSIONID = ? and NODEID = ?",
                    str(v.get("VERSIONID")), taskDefKey);
            if (rows.isEmpty()) {
                continue;
            }
            Map<String, Object> row = rows.get(0);
            if ("-1".equals(str(row.get("formType")))) {
                return null;
            }
            String start = blankToNull(str(row.get("startFormUrl")));
            String handle = blankToNull(str(row.get("handleFormUrl")));
            String legacy = handle != null ? handle : start;
            if (legacy == null && schemaProvider == null) {
                return null;
            }
            Map<String, Object> m = new LinkedHashMap<>(row);
            if (legacy != null) {
                m.put("legacyUrl", legacy);
            }
            Map<String, Object> enriched = FormBindingEnricher.enrich(m, schemaProvider, urlIndex);
            if (legacy == null && !FormBindingEnricher.prefersSchema(enriched)) {
                return null;
            }
            return enriched;
        }
        return null;
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String blankToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
