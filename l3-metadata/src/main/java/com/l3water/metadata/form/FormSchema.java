package com.l3water.metadata.form;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record FormSchema(String formId, String title, List<FormField> fields) {

    public FormSchema {
        if (formId == null || formId.isBlank()) {
            throw new IllegalArgumentException("formId 不能为空");
        }
        fields = fields == null ? List.of() : List.copyOf(fields);

        Set<String> seen = new HashSet<>();
        for (FormField f : fields) {
            if (!seen.add(f.key())) {
                throw new IllegalArgumentException("表单 " + formId + " 存在重复字段 key：" + f.key());
            }
        }
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("formId", formId);
        m.put("title", title == null ? "" : title);
        List<Map<String, Object>> list = new ArrayList<>();
        for (FormField f : fields) {
            list.add(f.toMap());
        }
        m.put("fields", list);
        return m;
    }
}
