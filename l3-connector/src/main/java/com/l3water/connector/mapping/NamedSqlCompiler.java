package com.l3water.connector.mapping;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class NamedSqlCompiler {

    private NamedSqlCompiler() {
    }

    public static SqlMappingCompiler.CompiledSql compile(SqlMapping mapping, String name,
                                                         Map<String, String> vars, Object... args) {
        String template = mapping.queries().get(name);
        if (template == null) {
            throw new IllegalArgumentException(
                    "映射 " + mapping.id() + " 没有命名查询 " + name + "；可用：" + mapping.queries().keySet());
        }
        String sql = collapse(render(template, vars));
        List<Object> bound = new ArrayList<>();
        for (Object a : args) {
            bound.add(a);
        }
        return new SqlMappingCompiler.CompiledSql(sql, bound);
    }

    private static String render(String text, Map<String, String> vars) {
        if (vars == null || vars.isEmpty()) {
            return text;
        }
        String out = text;
        for (Map.Entry<String, String> e : vars.entrySet()) {
            out = out.replace("${" + e.getKey() + "}", e.getValue());
        }
        return out;
    }

    private static String collapse(String s) {
        return s == null ? null : s.replaceAll("\\s+", " ").trim();
    }
}
