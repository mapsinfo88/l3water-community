package com.l3water.connector.mapping;

import java.util.List;
import java.util.Map;

public record SqlMapping(
        String schemaVersion,
        String id,
        int version,
        Source source,
        List<Projection> projection,
        List<Derived> derived,
        List<Filter> filters,
        List<OrderByRule> orderBy,
        String paginationSql,
        List<String> paginationBind,
        String countSql,
        Map<String, Map<String, String>> domains,
        Detail detail,
        Map<String, String> queries,
        Map<String, String> writes) {

    public SqlMapping {
        projection = projection == null ? List.of() : List.copyOf(projection);
        derived = derived == null ? List.of() : List.copyOf(derived);
        filters = filters == null ? List.of() : List.copyOf(filters);
        orderBy = orderBy == null ? List.of() : List.copyOf(orderBy);
        paginationBind = paginationBind == null ? List.of() : List.copyOf(paginationBind);
        domains = domains == null ? Map.of() : Map.copyOf(domains);
        queries = queries == null ? Map.of() : Map.copyOf(queries);
        writes = writes == null ? Map.of() : Map.copyOf(writes);
        if (source == null) {
            throw new IllegalArgumentException("mapping 缺少 source");
        }
        if (projection.isEmpty() && derived.isEmpty() && queries.isEmpty()) {
            throw new IllegalArgumentException("mapping 既无 projection/derived 也无 queries，生成不出任何 SQL");
        }
    }

    public record Source(String datasource, String table, String idColumn) {
    }

    public record Projection(String field, String column, String alias) {
    }

    public record Derived(String field, String alias, String sql) {
    }

    public record Filter(String key, Condition when, String sql, List<String> bind, boolean expand) {

        public Filter {
            bind = bind == null ? List.of() : List.copyOf(bind);
            if (expand && bind.size() != 1) {
                throw new IllegalArgumentException("expand 规则的 bind 必须恰好一个记号（实际 " + bind.size() + "）");
            }
        }
    }

    public enum Condition {
        PRESENT,
        ABSENT
    }

    public record Detail(List<Projection> extraProjection, String where, List<String> bind) {

        public Detail {
            extraProjection = extraProjection == null ? List.of() : List.copyOf(extraProjection);
            bind = bind == null ? List.of() : List.copyOf(bind);
            if (where == null || where.isBlank()) {
                throw new IllegalArgumentException("detail.where 不能为空");
            }
        }
    }

    public record OrderByRule(String key, String sql) {
    }
}
