package com.l3water.connector.mapping;

import com.l3water.connector.WorkListQuery;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class WorkListSqlCompiler {

    private WorkListSqlCompiler() {
    }

    public static SqlMappingCompiler.CompiledSql listQuery(SqlMapping m, String domain,
                                                           WorkListQuery q) {
        Map<String, String> vars = varsOf(m, domain);
        StringBuilder sql = new StringBuilder("select ");

        List<String> items = new ArrayList<>();
        for (SqlMapping.Projection p : m.projection()) {
            items.add(aliasized(render(p.column(), vars), render(p.alias(), vars), " "));
        }
        for (SqlMapping.Derived d : m.derived()) {
            items.add(collapse(render(d.sql(), vars)) + " as " + d.alias());
        }
        sql.append(String.join(", ", items));

        sql.append(" from ").append(render(m.source().table(), vars)).append(" t where 1=1");

        List<Object> args = new ArrayList<>();
        appendFilters(sql, args, m, vars, q);

        String order = orderSql(m, vars);
        if (order != null) {
            sql.append(" order by ").append(collapse(order));
        }
        if (m.paginationSql() != null) {
            sql.append(' ').append(collapse(m.paginationSql()));
            for (String token : m.paginationBind()) {
                args.add(resolve(token, q));
            }
        }
        return new SqlMappingCompiler.CompiledSql(sql.toString(), args);
    }

    public static SqlMappingCompiler.CompiledSql countQuery(SqlMapping m, String domain,
                                                            WorkListQuery q) {
        Map<String, String> vars = varsOf(m, domain);
        String template = m.countSql() != null
                ? m.countSql()
                : "select count(*) from ${table} where 1=1";
        StringBuilder sql = new StringBuilder(collapse(render(template, vars)));
        List<Object> args = new ArrayList<>();
        appendFilters(sql, args, m, vars, q);
        return new SqlMappingCompiler.CompiledSql(sql.toString(), args);
    }

    public static SqlMappingCompiler.CompiledSql detailQuery(SqlMapping m, String domain, String id) {
        Map<String, String> vars = varsOf(m, domain);
        StringBuilder sql = new StringBuilder("select ");

        List<String> items = new ArrayList<>();
        for (SqlMapping.Projection p : m.projection()) {
            items.add(aliasized(render(p.column(), vars), render(p.alias(), vars), " "));
        }
        for (SqlMapping.Derived d : m.derived()) {
            items.add(collapse(render(d.sql(), vars)) + " as " + d.alias());
        }
        if (m.detail() != null) {
            for (SqlMapping.Projection p : m.detail().extraProjection()) {
                items.add(aliasized(render(p.column(), vars), render(p.alias(), vars), " as "));
            }
        }
        sql.append(String.join(", ", items));
        sql.append(" from ").append(render(m.source().table(), vars)).append(" t");

        if (m.detail() != null) {
            sql.append(" where ").append(collapse(render(m.detail().where(), vars)));
        }
        return new SqlMappingCompiler.CompiledSql(sql.toString(), List.of(id));
    }

    private static Map<String, String> varsOf(SqlMapping m, String domain) {
        Map<String, String> vars = m.domains().get(domain);
        if (vars == null) {
            throw new IllegalArgumentException(
                    "映射 " + m.id() + " 没有域 " + domain + "；可用域：" + m.domains().keySet());
        }
        return vars;
    }

    private static String aliasized(String col, String alias, String keyword) {
        return alias == null || alias.isBlank() ? col : col + keyword + alias;
    }

    private static String render(String text, Map<String, String> vars) {
        if (text == null) {
            return null;
        }
        String out = text;
        for (Map.Entry<String, String> e : vars.entrySet()) {
            out = out.replace("${" + e.getKey() + "}", e.getValue());
        }
        return out;
    }

    private static void appendFilters(StringBuilder sql, List<Object> args, SqlMapping m,
                                      Map<String, String> vars, WorkListQuery q) {
        for (SqlMapping.Filter f : m.filters()) {
            boolean present = isPresent(f.key(), q);
            if ((f.when() == SqlMapping.Condition.PRESENT) != present) {
                continue;
            }
            String fragment = collapse(render(f.sql(), vars));

            if (f.expand()) {
                List<?> values = asList(resolve(f.bind().get(0), q));
                if (values.isEmpty()) {
                    continue;
                }
                String slots = String.join(",", Collections.nCopies(values.size(), "?"));
                fragment = fragment.replace("${slots}", slots);
                args.addAll(values);
            } else {
                for (String token : f.bind()) {
                    args.add(resolve(token, q));
                }
            }
            sql.append(" and ").append(fragment);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<?> asList(Object o) {
        if (o instanceof Collection<?> c) {
            return new ArrayList<>(c);
        }
        throw new IllegalArgumentException("expand 规则解析出的值不是集合: " + o);
    }

    private static boolean isPresent(String key, WorkListQuery q) {
        return switch (key) {
            case "taskStatuses" -> !q.taskStatuses().isEmpty();
            case "operators" -> !q.operators().isEmpty();
            case "startTime" -> notBlank(q.startTime());
            case "endTime" -> notBlank(q.endTime());
            case "keyword" -> notBlank(q.keyword());
            default -> throw new IllegalArgumentException("未知过滤键: " + key);
        };
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    static Object resolve(String token, WorkListQuery q) {
        return switch (token) {
            case "taskStatuses" -> q.statusList();
            case "operators" -> q.operatorList();
            case "startTime" -> parseTime(q.startTime());
            case "endTime" -> parseTime(q.endTime());
            case "keywordLike" -> "%" + q.keyword().trim() + "%";
            case "limit" -> q.pageSize();
            case "offset" -> (long) (q.pageNo() - 1) * q.pageSize();
            default -> throw new IllegalArgumentException("未知绑定记号: " + token);
        };
    }

    static Timestamp parseTime(String raw) {
        if (raw == null) {
            return null;
        }
        String v = raw.trim();
        try {
            if (v.length() == 10) {
                return Timestamp.valueOf(v + " 00:00:00");
            }
            if (v.length() == 19) {
                return Timestamp.valueOf(v);
            }
        } catch (IllegalArgumentException ignored) {

        }
        throw new IllegalArgumentException("时间格式转换发生异常！");
    }

    private static String orderSql(SqlMapping m, Map<String, String> vars) {
        for (SqlMapping.OrderByRule r : m.orderBy()) {
            if (r.key().equals("default")) {
                return render(r.sql(), vars);
            }
        }
        return m.orderBy().isEmpty() ? null : render(m.orderBy().get(0).sql(), vars);
    }

    private static String collapse(String s) {
        return s == null ? null : s.replaceAll("\\s+", " ").trim();
    }
}
