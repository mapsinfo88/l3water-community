package com.l3water.metadata.form;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record FormField(
        String key,
        String label,
        FieldType type,
        boolean required,
        String hint,
        Boolean multiline,
        Integer maxLength,
        String unit,
        Double min,
        Double max,
        Integer decimals,
        Integer minCount,
        Integer maxCount,
        Boolean autoFillFromGps,
        List<Option> options) {

    public record Option(String value, String label) {
    }

    public FormField {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("字段 key 不能为空");
        }

        if (!key.matches("[A-Za-z][A-Za-z0-9_]*")) {
            throw new IllegalArgumentException("字段 key 只能字母开头、字母数字下划线：" + key);
        }
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("字段 " + key + " 缺少 label");
        }
        if (type == null) {
            throw new IllegalArgumentException("字段 " + key + " 缺少 type");
        }
        options = options == null ? List.of() : List.copyOf(options);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", key);
        m.put("type", type.wireName());
        m.put("label", label);
        if (required) {
            m.put("required", true);
        }
        if (hint != null && !hint.isBlank()) {
            m.put("hint", hint);
        }
        if (multiline != null && multiline) {
            m.put("multiline", true);
        }
        if (maxLength != null) {
            m.put("maxLength", maxLength);
        }
        if (unit != null && !unit.isBlank()) {
            m.put("unit", unit);
        }
        if (min != null) {
            m.put("min", min);
        }
        if (max != null) {
            m.put("max", max);
        }
        if (decimals != null) {
            m.put("decimals", decimals);
        }
        if (minCount != null) {
            m.put("minCount", minCount);
        }
        if (maxCount != null) {
            m.put("maxCount", maxCount);
        }
        if (autoFillFromGps != null) {
            m.put("autoFillFromGps", autoFillFromGps);
        }
        if (!options.isEmpty()) {
            List<Map<String, Object>> opts = new ArrayList<>();
            for (Option o : options) {
                Map<String, Object> om = new LinkedHashMap<>();
                om.put("value", o.value());
                om.put("label", o.label());
                opts.add(om);
            }
            m.put("options", opts);
        }
        return m;
    }
}
