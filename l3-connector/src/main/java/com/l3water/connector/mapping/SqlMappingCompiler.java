package com.l3water.connector.mapping;

import com.l3water.connector.EventQuery;
import com.l3water.domain.event.EventRegState;

import java.util.ArrayList;
import java.util.List;

public final class SqlMappingCompiler {

    private SqlMappingCompiler() {
    }

    public record CompiledSql(String sql, List<Object> args) {

        public CompiledSql {
            args = List.copyOf(args);
        }
    }

    public static CompiledSql listQuery(SqlMapping m, EventQuery q) {
        StringBuilder sql = new StringBuilder("select ");

        List<String> items = new ArrayList<>();
        for (SqlMapping.Projection p : m.projection()) {
            items.add(p.column() + " " + p.alias());
        }
        for (SqlMapping.Derived d : m.derived()) {
            items.add(collapse(d.sql()) + " " + d.alias());
        }
        sql.append(String.join(", ", items));

        sql.append(" from ").append(m.source().table()).append(" where 1=1");

        List<Object> args = new ArrayList<>();
        appendFilters(sql, args, m, q);

        String orderSql = orderSql(m, q.regState());
        if (orderSql != null) {
            sql.append(" order by ").append(collapse(orderSql));
        }

        if (m.paginationSql() != null) {
            sql.append(' ').append(collapse(m.paginationSql()));
            for (String token : m.paginationBind()) {
                args.add(resolve(token, q));
            }
        }
        return new CompiledSql(sql.toString(), args);
    }

    public static CompiledSql countQuery(SqlMapping m, EventQuery q) {
        String template = m.countSql() != null
                ? m.countSql()
                : "select count(1) from ${table} where 1=1";
        StringBuilder sql = new StringBuilder(collapse(template).replace("${table}", m.source().table()));
        List<Object> args = new ArrayList<>();
        appendFilters(sql, args, m, q);
        return new CompiledSql(sql.toString(), args);
    }

    private static void appendFilters(StringBuilder sql, List<Object> args, SqlMapping m, EventQuery q) {
        for (SqlMapping.Filter f : m.filters()) {
            boolean present = isPresent(f.key(), q);
            boolean apply = (f.when() == SqlMapping.Condition.PRESENT) == present;
            if (!apply) {
                continue;
            }
            sql.append(" and ").append(collapse(f.sql()));
            for (String token : f.bind()) {
                args.add(resolve(token, q));
            }
        }
    }

    private static boolean isPresent(String key, EventQuery q) {
        return switch (key) {
            case "keyword" -> q.keyword() != null && !q.keyword().isBlank();
            case "regState" -> q.regState() != null;
            case "sourceId" -> q.sourceId() != null && !q.sourceId().isBlank();
            default -> throw new IllegalArgumentException("未知过滤键: " + key);
        };
    }

    static Object resolve(String token, EventQuery q) {
        return switch (token) {
            case "keyword" -> q.keyword();
            case "keywordLike" -> "%" + q.keyword() + "%";
            case "regState" -> q.regState() == null ? null : q.regState().code();
            case "sourceId" -> q.sourceId() == null ? null : q.sourceId().trim();
            case "limit" -> q.limit();
            case "offset" -> q.offset();
            default -> throw new IllegalArgumentException("未知绑定记号: " + token);
        };
    }

    private static String orderSql(SqlMapping m, EventRegState state) {
        String wanted = state == null ? "default" : state.name();
        String fallback = null;
        for (SqlMapping.OrderByRule r : m.orderBy()) {
            if (r.key().equals(wanted)) {
                return r.sql();
            }
            if (r.key().equals("default")) {
                fallback = r.sql();
            }
        }
        return fallback;
    }

    private static String collapse(String s) {
        return s == null ? null : s.replaceAll("\\s+", " ").trim();
    }
}
