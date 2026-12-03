package com.l3water.bpmadapter.admin;

import java.util.LinkedHashMap;
import java.util.Map;

import com.l3water.metadata.form.FieldSchemaProvider;
import com.l3water.metadata.form.FormSchema;
import com.l3water.metadata.form.LegacyFormUrlIndex;

public final class FormBindingEnricher {

    public static final String NO_FORM = "-1";

    private FormBindingEnricher() {
    }

    public static Map<String, Object> enrich(Map<String, Object> row,
                                             FieldSchemaProvider provider,
                                             LegacyFormUrlIndex urlMap) {
        Map<String, Object> out = new LinkedHashMap<>(row);
        String formType = row.get("formType") == null
                ? null : String.valueOf(row.get("formType")).trim();

        FormSchema schema = null;
        String matchedBy = null;

        if (provider != null && formType != null && !formType.isEmpty()
                && !NO_FORM.equals(formType)) {
            schema = provider.get(formType);
            if (schema != null) {
                matchedBy = "formType";
            }
        }

        if (schema == null && provider != null && urlMap != null) {

            String url = firstUrl(row);
            String formId = url == null ? null : urlMap.formIdOf(url);
            if (formId != null) {
                schema = provider.get(formId);
                if (schema != null) {
                    matchedBy = "legacyUrl";
                }
            }
        }

        if (schema != null) {
            out.put("renderer", "schema");
            out.put("schemaAvailable", Boolean.TRUE);
            out.put("schemaFormId", schema.formId());
            out.put("schemaTitle", schema.title() == null ? "" : schema.title());
            out.put("schemaFieldCount", schema.fields().size());
            out.put("schemaMatchedBy", matchedBy);
        } else {
            out.put("renderer", "legacy");
            out.put("schemaAvailable", Boolean.FALSE);
        }
        return out;
    }

    public static Map<String, Object> enrich(Map<String, Object> row, FieldSchemaProvider provider) {
        return enrich(row, provider, null);
    }

    private static String firstUrl(Map<String, Object> row) {
        for (String key : new String[] {"handleFormUrl", "startFormUrl"}) {
            Object v = row.get(key);
            if (v != null && !String.valueOf(v).isBlank()) {
                return String.valueOf(v).trim();
            }
        }
        return null;
    }

    public static boolean prefersSchema(Map<String, Object> enriched) {
        return "schema".equals(enriched.get("renderer"));
    }
}
