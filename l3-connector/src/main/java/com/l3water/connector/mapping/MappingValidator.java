package com.l3water.connector.mapping;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MappingValidator {

    public enum Severity {
        ERROR,
        WARN
    }

    public record Issue(Severity severity, String code, String location, String message) {
    }

    public record Report(String mappingId, List<Issue> issues) {

        public Report {
            issues = List.copyOf(issues);
        }

        public boolean hasErrors() {
            return issues.stream().anyMatch(i -> i.severity() == Severity.ERROR);
        }

        public List<Issue> errors() {
            return issues.stream().filter(i -> i.severity() == Severity.ERROR).toList();
        }

        public String summary() {
            long e = issues.stream().filter(i -> i.severity() == Severity.ERROR).count();
            long w = issues.size() - e;
            return (e == 0 ? "通过" : "失败") + "（错误 " + e + "，告警 " + w + "）";
        }
    }

    private static final Set<String> RUNTIME_PLACEHOLDERS =
            Set.of("table", "pk", "assignments", "columns", "placeholders", "slots", "where", "orderBy");

    private static final Pattern VAR = Pattern.compile("\\$\\{([A-Za-z0-9_]+)}");
    private static final String SUPPORTED_SCHEMA = "1.0";

    private MappingValidator() {
    }

    public static Report validateText(String yamlText) {
        SqlMapping mapping;
        try {
            mapping = YamlMappingLoader.load(yamlText);
        } catch (RuntimeException e) {
            return new Report(null, List.of(new Issue(Severity.ERROR, "LOAD_FAILED", "yaml",
                    "映射无法解析：" + e.getMessage())));
        }
        return validate(mapping);
    }

    public static Report validate(SqlMapping m) {
        List<Issue> issues = new ArrayList<>();

        if (m.id() == null || m.id().isBlank()) {
            issues.add(new Issue(Severity.ERROR, "ID_BLANK", "id", "映射 id 不能为空"));
        }
        if (m.version() <= 0) {
            issues.add(new Issue(Severity.ERROR, "VERSION_INVALID", "version",
                    "version 必须为正数（实际 " + m.version() + "）"));
        }
        if (m.schemaVersion() != null && !SUPPORTED_SCHEMA.equals(m.schemaVersion())) {
            issues.add(new Issue(Severity.WARN, "SCHEMA_VERSION_UNKNOWN", "schemaVersion",
                    "规范版本 " + m.schemaVersion() + " 与当前支持的 " + SUPPORTED_SCHEMA + " 不同"));
        }

        checkDomains(m, issues);
        checkProjection(m, issues);
        checkFilters(m, issues);
        checkOrderBy(m, issues);
        checkPagination(m, issues);
        checkDetail(m, issues);

        return new Report(m.id(), issues);
    }

    private static void checkDomains(SqlMapping m, List<Issue> issues) {
        Set<String> used = collectVars(m);
        if (used.isEmpty()) {
            return;
        }
        Map<String, Map<String, String>> domains = m.domains();
        if (domains.isEmpty()) {
            for (String v : used) {
                if (!RUNTIME_PLACEHOLDERS.contains(v)) {
                    issues.add(new Issue(Severity.WARN, "VAR_UNRESOLVED", "domains",
                            "占位符 ${" + v + "} 没有 domains 提供，确认是否由调用方在运行期注入"));
                }
            }
            return;
        }

        Set<String> providedByAny = new LinkedHashSet<>();
        for (Map<String, String> d : domains.values()) {
            providedByAny.addAll(d.keySet());
        }

        for (String v : used) {
            if (providedByAny.contains(v)) {

                for (Map.Entry<String, Map<String, String>> e : domains.entrySet()) {
                    if (!e.getValue().containsKey(v)) {
                        issues.add(new Issue(Severity.ERROR, "DOMAIN_VAR_MISSING",
                                "domains." + e.getKey(),
                                "域 " + e.getKey() + " 缺少变量 " + v + "（其他域都有）——该域请求会在编译期失败"));
                    }
                }
            } else if (!RUNTIME_PLACEHOLDERS.contains(v)) {
                issues.add(new Issue(Severity.WARN, "VAR_UNRESOLVED", "domains",
                        "占位符 ${" + v + "} 不在任何域的变量里，确认是否由调用方在运行期注入"));
            }
        }

        for (Map.Entry<String, Map<String, String>> e : domains.entrySet()) {
            for (Map.Entry<String, String> v : e.getValue().entrySet()) {
                if (v.getValue() == null || v.getValue().isBlank()) {
                    issues.add(new Issue(Severity.ERROR, "DOMAIN_VAR_BLANK",
                            "domains." + e.getKey() + "." + v.getKey(), "变量值为空"));
                }
            }
        }
    }

    private static Set<String> collectVars(SqlMapping m) {
        Set<String> vars = new LinkedHashSet<>();
        addVars(vars, m.source().table());
        for (SqlMapping.Projection p : m.projection()) {
            addVars(vars, p.column());

            addVars(vars, p.alias());
        }
        for (SqlMapping.Derived d : m.derived()) {
            addVars(vars, d.sql());
        }
        for (SqlMapping.Filter f : m.filters()) {
            addVars(vars, f.sql());
        }

        for (SqlMapping.OrderByRule r : m.orderBy()) {
            addVars(vars, r.sql());
        }
        addVars(vars, m.paginationSql());
        addVars(vars, m.countSql());
        if (m.detail() != null) {
            addVars(vars, m.detail().where());

            m.detail().extraProjection().forEach(p -> {
                addVars(vars, p.column());
                addVars(vars, p.alias());
            });
        }
        m.queries().values().forEach(q -> addVars(vars, q));
        m.writes().values().forEach(w -> addVars(vars, w));
        return vars;
    }

    private static void addVars(Set<String> into, String text) {
        if (text == null) {
            return;
        }
        Matcher matcher = VAR.matcher(text);
        while (matcher.find()) {
            into.add(matcher.group(1));
        }
    }

    private static void checkProjection(SqlMapping m, List<Issue> issues) {
        Map<String, Integer> fieldSeen = new LinkedHashMap<>();
        Map<String, Integer> aliasSeen = new LinkedHashMap<>();
        for (int i = 0; i < m.projection().size(); i++) {
            SqlMapping.Projection p = m.projection().get(i);
            if (p.field() != null && !p.field().isBlank()) {
                Integer prev = fieldSeen.put(p.field(), i);
                if (prev != null) {
                    issues.add(new Issue(Severity.ERROR, "PROJECTION_FIELD_DUP", "projection[" + i + "]",
                            "领域字段 " + p.field() + " 重复（与 projection[" + prev + "] 冲突），响应键会被覆盖"));
                }
            }
            noteAlias(aliasSeen, p.alias(), i, "projection", issues);
        }
        for (int i = 0; i < m.derived().size(); i++) {
            noteAlias(aliasSeen, m.derived().get(i).alias(), i, "derived", issues);
        }
    }

    private static void noteAlias(Map<String, Integer> seen, String alias, int index, String where,
                                  List<Issue> issues) {
        if (alias == null || alias.isBlank()) {
            return;
        }
        Integer prev = seen.put(alias, index);
        if (prev != null) {
            issues.add(new Issue(Severity.ERROR, "ALIAS_DUP", where + "[" + index + "]",
                    "SQL 别名 " + alias + " 重复（与更早的列冲突），后者会覆盖前者"));
        }
    }

    private static void checkFilters(SqlMapping m, List<Issue> issues) {

        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < m.filters().size(); i++) {
            SqlMapping.Filter f = m.filters().get(i);
            if (f.key() == null || f.key().isBlank()) {
                issues.add(new Issue(Severity.ERROR, "FILTER_KEY_BLANK", "filters[" + i + "]",
                        "过滤规则 key 不能为空"));
                continue;
            }
            String id = f.key() + "/" + f.when();
            if (!seen.add(id)) {
                issues.add(new Issue(Severity.ERROR, "FILTER_DUP", "filters[" + i + "]",
                        "过滤规则 " + f.key() + "（when=" + f.when() + "）重复，SQL 条件会被拼两次"));
            }
            if (f.bind().isEmpty() && hasPlaceholder(f.sql())) {
                issues.add(new Issue(Severity.WARN, "FILTER_BIND_EMPTY", "filters[" + i + "].bind",
                        "SQL 里有占位符但没有 bind——参数会由调用方按位置补，确认是否符合预期"));
            }
            if (!f.expand() && !hasVariable(f.sql())) {
                int q = countQuestionMarks(f.sql());
                if (q != f.bind().size()) {
                    issues.add(new Issue(Severity.ERROR, "FILTER_BIND_MISMATCH", "filters[" + i + "]",
                            "SQL 有 " + q + " 个 ?，但 bind 给了 " + f.bind().size() + " 个记号"));
                }
            }
        }
    }

    private static void checkOrderBy(SqlMapping m, List<Issue> issues) {
        if (m.orderBy().isEmpty()) {
            return;
        }
        Set<String> keys = new LinkedHashSet<>();
        boolean hasDefault = false;
        for (SqlMapping.OrderByRule r : m.orderBy()) {
            if ("default".equals(r.key())) {
                hasDefault = true;
            }
            if (!keys.add(r.key())) {
                issues.add(new Issue(Severity.WARN, "ORDER_BY_DUP", "orderBy." + r.key(),
                        "排序键重复，后一条会覆盖前一条"));
            }
            if (r.sql() == null || r.sql().isBlank()) {
                issues.add(new Issue(Severity.ERROR, "ORDER_BY_BLANK", "orderBy." + r.key(),
                        "排序片段为空"));
            }
        }
        if (!hasDefault) {
            issues.add(new Issue(Severity.ERROR, "ORDER_BY_NO_DEFAULT", "orderBy",
                    "缺少 default 排序：没有匹配到状态键的请求会生成无 ORDER BY 的 SQL，翻页结果不稳定"));
        }
    }

    private static void checkPagination(SqlMapping m, List<Issue> issues) {
        String sql = m.paginationSql();
        if (sql == null || sql.isBlank()) {
            if (!m.paginationBind().isEmpty()) {
                issues.add(new Issue(Severity.WARN, "PAGINATION_BIND_ORPHAN", "pagination.bind",
                        "没有分页 SQL 却配了 bind"));
            }
            return;
        }
        int q = countQuestionMarks(sql);
        if (q != m.paginationBind().size()) {
            issues.add(new Issue(Severity.ERROR, "PAGINATION_BIND_MISMATCH", "pagination",
                    "分页片段有 " + q + " 个 ?，但 bind 给了 " + m.paginationBind().size() + " 个记号"));
        }
    }

    private static void checkDetail(SqlMapping m, List<Issue> issues) {
        SqlMapping.Detail d = m.detail();
        if (d == null) {
            return;
        }
        int q = countQuestionMarks(d.where());
        if (q != d.bind().size()) {
            issues.add(new Issue(Severity.ERROR, "DETAIL_BIND_MISMATCH", "detail",
                    "detail.where 有 " + q + " 个 ?，但 bind 给了 " + d.bind().size() + " 个记号"));
        }
    }

    private static boolean hasPlaceholder(String sql) {
        return sql != null && sql.indexOf('?') >= 0;
    }

    private static boolean hasVariable(String sql) {
        return sql != null && VAR.matcher(sql).find();
    }

    private static int countQuestionMarks(String sql) {
        if (sql == null) {
            return 0;
        }
        int n = 0;
        for (int i = 0; i < sql.length(); i++) {
            if (sql.charAt(i) == '?') {
                n++;
            }
        }
        return n;
    }
}
