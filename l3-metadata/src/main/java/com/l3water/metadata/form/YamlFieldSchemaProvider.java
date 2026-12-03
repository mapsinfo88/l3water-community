package com.l3water.metadata.form;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.yaml.snakeyaml.Yaml;

public final class YamlFieldSchemaProvider implements FieldSchemaProvider {

    private static final Set<String> FIELD_KEYS = Set.of(
            "key", "type", "label", "required", "hint", "multiline", "maxLength",
            "unit", "min", "max", "decimals", "minCount", "maxCount", "autoFillFromGps", "options");

    private static final Set<String> FORM_KEYS = Set.of("formId", "title", "fields");

    private final Map<String, FormSchema> schemas;

    public YamlFieldSchemaProvider() {
        this("form-schema");
    }

    public YamlFieldSchemaProvider(String baseDir) {
        this.schemas = load(baseDir);
    }

    @Override
    public FormSchema get(String formId) {
        return formId == null ? null : schemas.get(formId.trim());
    }

    @Override
    public List<FormSchema> all() {
        return List.copyOf(schemas.values());
    }

    @Override
    public List<String> formIds() {
        return List.copyOf(schemas.keySet());
    }

    private static Map<String, FormSchema> load(String baseDir) {
        String indexText = readAll(baseDir + "/index.txt");
        List<String> ids = new ArrayList<>();
        for (String line : indexText.split("\\R")) {
            String t = line.trim();
            if (!t.isEmpty()) {
                ids.add(t);
            }
        }
        if (ids.isEmpty()) {
            throw new IllegalStateException(baseDir + "/index.txt 为空或不存在");
        }

        Map<String, FormSchema> out = new LinkedHashMap<>();
        for (String id : ids) {
            FormSchema s = parseOne(readAll(baseDir + "/" + id + ".yaml"), id);
            if (out.put(s.formId(), s) != null) {
                throw new IllegalStateException("表单 formId 重复：" + s.formId());
            }
        }
        return out;
    }

    private static String readAll(String resource) {
        try (InputStream in = YamlFieldSchemaProvider.class.getClassLoader()
                .getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("classpath 缺少 " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("读取 " + resource + " 失败", e);
        }
    }

    private static FormSchema parseOne(String yamlText, String expectedId) {
        Object root = new Yaml().load(yamlText);
        if (!(root instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException(expectedId + ".yaml 顶层不是 map");
        }
        rejectUnknown(map, FORM_KEYS, expectedId);

        String formId = str(map, "formId", expectedId);
        String title = map.get("title") == null ? "" : String.valueOf(map.get("title"));

        List<FormField> fields = new ArrayList<>();
        Object rawFields = map.get("fields");
        if (rawFields instanceof List<?> list) {
            for (Object o : list) {
                if (!(o instanceof Map<?, ?> fm)) {
                    throw new IllegalArgumentException(formId + " 的 fields 元素不是 map");
                }
                fields.add(parseField(fm, formId));
            }
        }

        if (!expectedId.equals(formId)) {
            throw new IllegalArgumentException(
                    "文件名与 formId 不一致：" + expectedId + ".yaml 里写的是 " + formId
                            + "（重命名表单时必须同时改两者，否则索引指向错误）");
        }
        return new FormSchema(formId, title, fields);
    }

    private static FormField parseField(Map<?, ?> fm, String formId) {
        rejectUnknown(fm, FIELD_KEYS, formId + " 的字段");

        String key = str(fm, "key", formId);
        String label = str(fm, "label", key);
        FieldType type = FieldType.from(str(fm, "type", key));

        Boolean multiline = bool(fm, "multiline");
        Integer maxLength = integer(fm, "maxLength");
        String unit = fm.get("unit") == null ? null : String.valueOf(fm.get("unit"));
        Double min = dbl(fm, "min");
        Double max = dbl(fm, "max");
        Integer decimals = integer(fm, "decimals");
        Integer minCount = integer(fm, "minCount");
        Integer maxCount = integer(fm, "maxCount");
        Boolean autoFill = bool(fm, "autoFillFromGps");

        List<FormField.Option> options = new ArrayList<>();
        if (fm.get("options") instanceof List<?> opts) {
            for (Object o : opts) {
                if (!(o instanceof Map<?, ?> om)) {
                    throw new IllegalArgumentException(key + " 的 options 元素不是 map");
                }
                options.add(new FormField.Option(
                        String.valueOf(om.get("value")), String.valueOf(om.get("label"))));
            }
        }

        boolean required = Boolean.TRUE.equals(bool(fm, "required"));
        String hint = fm.get("hint") == null ? null : String.valueOf(fm.get("hint"));

        return new FormField(key, label, type, required, hint, multiline, maxLength,
                unit, min, max, decimals, minCount, maxCount, autoFill, options);
    }

    private static void rejectUnknown(Map<?, ?> m, Set<String> allowed, String where) {
        for (Object k : m.keySet()) {
            if (!allowed.contains(String.valueOf(k))) {
                throw new IllegalArgumentException(where + " 出现未知键：" + k
                        + "（拼错的键会被静默忽略，所以这里直接报错）");
            }
        }
    }

    private static String str(Map<?, ?> m, String key, String where) {
        Object v = m.get(key);
        if (v == null || String.valueOf(v).isBlank()) {
            throw new IllegalArgumentException(where + " 缺少必填键：" + key);
        }
        return String.valueOf(v);
    }

    private static Boolean bool(Map<?, ?> m, String key) {
        Object v = m.get(key);
        return v == null ? null : Boolean.valueOf(String.valueOf(v));
    }

    private static Integer integer(Map<?, ?> m, String key) {
        Object v = m.get(key);
        return v instanceof Number n ? Integer.valueOf(n.intValue()) : null;
    }

    private static Double dbl(Map<?, ?> m, String key) {
        Object v = m.get(key);
        return v instanceof Number n ? Double.valueOf(n.doubleValue()) : null;
    }
}
