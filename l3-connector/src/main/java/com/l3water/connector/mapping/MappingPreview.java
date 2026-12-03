package com.l3water.connector.mapping;

import com.l3water.connector.EventQuery;
import com.l3water.connector.WorkListQuery;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class MappingPreview {

    public enum Kind {

        LIST,

        COUNT,

        DETAIL,

        WORK_LIST,

        WORK_COUNT,

        NAMED
    }

    public record Result(Kind kind, String domain, String sql, List<Object> args, List<String> warnings) {

        public Result {
            args = List.copyOf(args);
            warnings = List.copyOf(warnings);
        }

        public boolean argsMatchPlaceholders() {
            return countQuestionMarks(sql) == args.size();
        }
    }

    private MappingPreview() {
    }

    public static Result list(SqlMapping m, EventQuery q) {
        return of(Kind.LIST, null, SqlMappingCompiler.listQuery(m, q));
    }

    public static Result count(SqlMapping m, EventQuery q) {
        return of(Kind.COUNT, null, SqlMappingCompiler.countQuery(m, q));
    }

    public static Result workList(SqlMapping m, String domain, WorkListQuery q) {
        return of(Kind.WORK_LIST, domain, WorkListSqlCompiler.listQuery(m, domain, q));
    }

    public static Result workCount(SqlMapping m, String domain, WorkListQuery q) {
        return of(Kind.WORK_COUNT, domain, WorkListSqlCompiler.countQuery(m, domain, q));
    }

    public static Result detail(SqlMapping m, String domain, String id) {
        return of(Kind.DETAIL, domain, WorkListSqlCompiler.detailQuery(m, domain, id));
    }

    public static Result named(SqlMapping m, String name, Map<String, String> vars, Object... args) {
        return of(Kind.NAMED, null, NamedSqlCompiler.compile(m, name, vars, args));
    }

    public static EventQuery eventQuery(String keyword, Integer isReg, String sourceId,
                                        Integer offset, Integer limit) {
        return EventQuery.of(
                blankToNull(keyword),
                isReg,
                blankToNull(sourceId),
                offset == null ? 0 : offset,
                limit == null ? 20 : limit);
    }

    public static WorkListQuery workListQuery(List<String> taskStatuses, String startTime, String endTime,
                                              String keyword, List<String> operators,
                                              Integer pageNo, Integer pageSize) {
        return WorkListQuery.of(
                nonBlank(taskStatuses),
                blankToNull(startTime),
                blankToNull(endTime),
                blankToNull(keyword),
                nonBlank(operators),
                pageNo == null ? 1 : pageNo,
                pageSize == null ? 20 : pageSize);
    }

    public static Kind suggestKind(SqlMapping m) {
        if (!m.domains().isEmpty()) {
            return Kind.WORK_LIST;
        }
        if (!m.projection().isEmpty() || !m.derived().isEmpty()) {
            return Kind.LIST;
        }
        return Kind.NAMED;
    }

    private static Result of(Kind kind, String domain, SqlMappingCompiler.CompiledSql compiled) {
        List<String> warnings = new ArrayList<>();
        int placeholders = countQuestionMarks(compiled.sql());
        int bound = compiled.args().size();
        if (placeholders != bound) {

            warnings.add("SQL 有 " + placeholders + " 个占位符，但绑定参数 " + bound
                    + " 个——执行时会报参数个数不匹配");
        }

        return new Result(kind, domain, compiled.sql(), compiled.args(), warnings);
    }

    private static int countQuestionMarks(String sql) {
        int n = 0;
        for (int i = 0; i < sql.length(); i++) {
            if (sql.charAt(i) == '?') {
                n++;
            }
        }
        return n;
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }

    private static List<String> nonBlank(List<String> values) {
        if (values == null) {
            return null;
        }
        List<String> out = new ArrayList<>();
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                out.add(v);
            }
        }
        return out.isEmpty() ? null : out;
    }
}
