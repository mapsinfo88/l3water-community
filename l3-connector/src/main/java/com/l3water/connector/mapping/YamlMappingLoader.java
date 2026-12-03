package com.l3water.connector.mapping;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.DuplicateKeyException;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public final class YamlMappingLoader {

    private YamlMappingLoader() {
    }

    public static SqlMapping loadFromClasspath(String resourcePath) {
        try (InputStream in = YamlMappingLoader.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalArgumentException("找不到映射资源: " + resourcePath);
            }
            return load(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            throw new IllegalStateException("读取映射资源失败: " + resourcePath, e);
        }
    }

    public static SqlMapping loadFromFile(java.nio.file.Path path) {
        if (path == null) {
            throw new IllegalArgumentException("映射文件路径为空");
        }
        if (!java.nio.file.Files.isReadable(path)) {
            throw new IllegalArgumentException("映射文件不可读: " + path);
        }
        try {
            return load(java.nio.file.Files.readString(path, java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            throw new IllegalStateException("读取映射文件失败: " + path, e);
        }
    }

    public static SqlMapping loadByLocation(String location) {
        if (location == null || location.isBlank()) {
            throw new IllegalArgumentException("映射位置为空");
        }
        String loc = location.trim();
        if (loc.startsWith("file:")) {
            return loadFromFile(java.nio.file.Path.of(loc.substring("file:".length())));
        }
        String cp = loc.startsWith("classpath:") ? loc.substring("classpath:".length()) : loc;
        return loadFromClasspath(cp);
    }

    public static SqlMapping load(String yamlText) {
        Object root;
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        try {
            root = new Yaml(new SafeConstructor(options)).load(yamlText);
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("映射文件 YAML 包含重复键: " + e.getMessage(), e);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("映射文件 YAML 解析失败: " + e.getMessage(), e);
        }
        if (!(root instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("映射文件顶层必须是 map");
        }
        rejectUnknownKeys(map, ROOT_KEYS, "顶层");

        String schemaVersion = str(map, "schemaVersion", true, "schemaVersion");
        String id = str(map, "id", true, "id");
        int version = intVal(map, "version", true, "version");

        SqlMapping.Source source = parseSource(asMap(map.get("source"), "source"));

        List<SqlMapping.Projection> projection = parseProjection(
                asList(map.get("projection"), "projection"), "projection");

        List<SqlMapping.Derived> derived = new ArrayList<>();
        List<Map<?, ?>> rawDerived = asList(map.get("derived"), "derived");
        for (int i = 0; i < rawDerived.size(); i++) {
            Map<?, ?> d = rawDerived.get(i);
            String where = "derived[" + i + "]";
            rejectUnknownKeys(d, DERIVED_KEYS, where);
            derived.add(new SqlMapping.Derived(str(d, "field", true, where + ".field"),
                    str(d, "alias", true, where + ".alias"), str(d, "sql", true, where + ".sql")));
        }

        List<SqlMapping.Filter> filters = new ArrayList<>();
        List<Map<?, ?>> rawFilters = asList(map.get("filters"), "filters");
        for (int i = 0; i < rawFilters.size(); i++) {
            Map<?, ?> f = rawFilters.get(i);
            String where = "filters[" + i + "]";
            rejectUnknownKeys(f, FILTER_KEYS, where);
            String when = str(f, "when", true, where + ".when").toUpperCase();
            SqlMapping.Condition cond;
            try {
                cond = SqlMapping.Condition.valueOf(when);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(where + ".when 只能是 present/absent，实际: " + when, e);
            }
            List<String> bind = stringList(f.get("bind"), where + ".bind");
            boolean expand = boolVal(f.get("expand"), where + ".expand");
            filters.add(new SqlMapping.Filter(str(f, "key", true, where + ".key"), cond,
                    str(f, "sql", true, where + ".sql"), bind, expand));
        }

        List<SqlMapping.OrderByRule> orderBy = new ArrayList<>();
        Map<?, ?> ob = optionalMap(map.get("orderBy"), "orderBy");
        if (ob != null) {
            for (Map.Entry<?, ?> e : ob.entrySet()) {
                String name = scalar(e.getKey(), "orderBy 的键");
                orderBy.add(new SqlMapping.OrderByRule(name, scalar(e.getValue(), "orderBy." + name)));
            }
        }

        String paginationSql = null;
        List<String> paginationBind = new ArrayList<>();
        Map<?, ?> pg = optionalMap(map.get("pagination"), "pagination");
        if (pg != null) {
            rejectUnknownKeys(pg, PAGINATION_KEYS, "pagination");
            paginationSql = str(pg, "sql", true, "pagination.sql");
            paginationBind = stringList(pg.get("bind"), "pagination.bind");
        }
        Map<?, ?> ct = optionalMap(map.get("count"), "count");
        if (ct != null) {
            rejectUnknownKeys(ct, COUNT_KEYS, "count");
        }
        String countSql = ct == null ? null : str(ct, "sql", true, "count.sql");

        Map<String, Map<String, String>> domains = new java.util.LinkedHashMap<>();
        Map<?, ?> dm = optionalMap(map.get("domains"), "domains");
        if (dm != null) {
            for (Map.Entry<?, ?> e : dm.entrySet()) {
                String domain = scalar(e.getKey(), "domains 的键");
                String where = "domains." + domain;
                Map<String, String> vars = new java.util.LinkedHashMap<>();
                for (Map.Entry<?, ?> ve : asMap(e.getValue(), where).entrySet()) {
                    String key = scalar(ve.getKey(), where + " 的键");
                    vars.put(key, scalar(ve.getValue(), where + "." + key));
                }
                domains.put(domain, vars);
            }
        }

        SqlMapping.Detail detail = parseDetail(map);
        Map<String, String> queries = parseQueries(map);
        Map<String, String> writes = parseNamedTemplates(map, "writes");

        return new SqlMapping(schemaVersion, id, version, source, projection, derived, filters,
                orderBy, paginationSql, paginationBind, countSql, domains, detail, queries, writes);
    }

    private static final List<String> ROOT_KEYS = List.of(
            "schemaVersion", "kind", "id", "version", "updatedAt",
            "source", "domains", "projection", "derived", "filters", "orderBy", "pagination",
            "count", "detail",
            "columns", "valueMaps", "lists", "queries", "writes", "note");
    private static final List<String> SOURCE_KEYS = List.of("datasource", "table", "idColumn");
    private static final List<String> PROJECTION_KEYS = List.of("field", "column", "alias");
    private static final List<String> DERIVED_KEYS = List.of("field", "alias", "sql");
    private static final List<String> FILTER_KEYS = List.of("key", "when", "sql", "bind", "expand");
    private static final List<String> PAGINATION_KEYS = List.of("sql", "bind");
    private static final List<String> COUNT_KEYS = List.of("sql");
    private static final List<String> DETAIL_KEYS = List.of("extraProjection", "where", "bind");
    private static final List<String> TEMPLATE_KEYS = List.of("sql");

    private static void rejectUnknownKeys(Map<?, ?> map, List<String> allowed, String where) {
        for (Object k : map.keySet()) {
            String key = scalar(k, where + " 的键");
            if (!allowed.contains(key)) {
                throw new IllegalArgumentException(
                        where + " 出现未知键: " + key + "（规范要求未知键直接失败，不静默忽略）");
            }
        }
    }

    private static SqlMapping.Source parseSource(Map<?, ?> m) {
        rejectUnknownKeys(m, SOURCE_KEYS, "source");

        return new SqlMapping.Source(str(m, "datasource", true, "source.datasource"),
                str(m, "table", false, "source.table"), str(m, "idColumn", false, "source.idColumn"));
    }

    private static SqlMapping.Detail parseDetail(Map<?, ?> root) {
        Map<?, ?> d = optionalMap(root.get("detail"), "detail");
        if (d == null) {
            return null;
        }
        rejectUnknownKeys(d, DETAIL_KEYS, "detail");
        List<SqlMapping.Projection> extra = parseProjection(
                asList(d.get("extraProjection"), "detail.extraProjection"), "detail.extraProjection");
        return new SqlMapping.Detail(extra, str(d, "where", true, "detail.where"),
                stringList(d.get("bind"), "detail.bind"));
    }

    private static List<SqlMapping.Projection> parseProjection(List<Map<?, ?>> items, String where) {
        List<SqlMapping.Projection> out = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Map<?, ?> p = items.get(i);
            String item = where + "[" + i + "]";
            rejectUnknownKeys(p, PROJECTION_KEYS, item);

            out.add(new SqlMapping.Projection(str(p, "field", false, item + ".field"),
                    str(p, "column", true, item + ".column"), str(p, "alias", false, item + ".alias")));
        }
        return out;
    }

    private static Map<String, String> parseQueries(Map<?, ?> root) {
        return parseNamedTemplates(root, "queries");
    }

    private static Map<String, String> parseNamedTemplates(Map<?, ?> root, String section) {
        Map<String, String> out = new java.util.LinkedHashMap<>();
        Object raw = root.get(section);
        if (raw == null) {
            return out;
        }
        if (!(raw instanceof Map<?, ?> qm)) {
            throw new IllegalArgumentException(section + " 必须是 map");
        }
        for (Map.Entry<?, ?> e : qm.entrySet()) {
            String name = scalar(e.getKey(), section + " 的键");
            String where = section + "." + name;
            Object v = e.getValue();
            if (v instanceof Map<?, ?> vm) {
                rejectUnknownKeys(vm, TEMPLATE_KEYS, where);
                out.put(name, str(vm, "sql", true, where + ".sql"));
            } else if (v != null) {
                out.put(name, scalar(v, where));
            } else {
                throw new IllegalArgumentException(where + " 不能为空");
            }
        }
        return out;
    }

    private static Map<?, ?> optionalMap(Object o, String name) {
        return o == null ? null : asMap(o, name);
    }

    private static Map<?, ?> asMap(Object o, String name) {
        if (!(o instanceof Map<?, ?> m)) {
            throw new IllegalArgumentException(name + " 必须是 map");
        }
        return m;
    }

    private static List<Map<?, ?>> asList(Object o, String name) {
        if (o == null) {
            return List.of();
        }
        if (!(o instanceof List<?> l)) {
            throw new IllegalArgumentException(name + " 必须是 list");
        }
        List<Map<?, ?>> out = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) {
            Object item = l.get(i);
            if (!(item instanceof Map<?, ?> m)) {
                throw new IllegalArgumentException(name + "[" + i + "] 必须是 map");
            }
            out.add(m);
        }
        return out;
    }

    private static List<String> stringList(Object value, String where) {
        if (value == null) {
            return List.of();
        }
        if (!(value instanceof List<?> list)) {
            throw new IllegalArgumentException(where + " 必须是 list");
        }
        List<String> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            out.add(scalar(list.get(i), where + "[" + i + "]"));
        }
        return out;
    }

    private static boolean boolVal(Object value, String where) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof String s && ("true".equalsIgnoreCase(s) || "false".equalsIgnoreCase(s))) {
            return Boolean.parseBoolean(s);
        }
        throw new IllegalArgumentException(where + " 必须是布尔值 true/false");
    }

    private static String str(Map<?, ?> m, String key, boolean required, String where) {
        Object v = m.get(key);
        if (v == null) {
            if (required) {
                throw new IllegalArgumentException("缺少必填字段: " + where);
            }
            return null;
        }
        return scalar(v, where);
    }

    private static int intVal(Map<?, ?> m, String key, boolean required, String where) {
        Object v = m.get(key);
        if (v == null) {
            if (required) {
                throw new IllegalArgumentException("缺少必填字段: " + where);
            }
            return 0;
        }
        String text = scalar(v, where);
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(where + " 必须是整数，实际: " + text, e);
        }
    }

    private static String scalar(Object value, String where) {
        if (value == null) {
            throw new IllegalArgumentException(where + " 不能为空");
        }
        if (!(value instanceof String || value instanceof Number || value instanceof Boolean
                || value instanceof java.util.Date)) {
            throw new IllegalArgumentException(where + " 必须是标量，实际类型: " + typeName(value));
        }
        return String.valueOf(value);
    }

    private static String typeName(Object value) {
        if (value instanceof Map<?, ?>) {
            return "map";
        }
        if (value instanceof List<?>) {
            return "list";
        }
        if (value instanceof Collection<?>) {
            return "collection";
        }
        if (value.getClass().isArray()) {
            return "array";
        }
        return value.getClass().getSimpleName();
    }
}
