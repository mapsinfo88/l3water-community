package com.l3water.connector.mapping;

import java.util.List;

public final class WriteSqlCompiler {

    private WriteSqlCompiler() {
    }

    public static String updateSql(SqlMapping mapping, String table, String pk,
                                   List<String> columns) {
        if (columns == null || columns.isEmpty()) {
            return null;
        }
        String template = mapping.writes().get("update");
        if (template == null) {
            throw new IllegalArgumentException(
                    "映射 " + mapping.id() + " 没有 writes.update 模板");
        }
        StringBuilder assignments = new StringBuilder();
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                assignments.append(", ");
            }
            assignments.append(columns.get(i)).append(" = ?");
        }
        String sql = template
                .replace("${table}", table)
                .replace("${pk}", pk)
                .replace("${assignments}", assignments.toString());
        if (sql.contains("${")) {
            throw new IllegalArgumentException("writes.update 模板仍有未替换变量：" + sql);
        }
        return collapse(sql);
    }

    private static String collapse(String s) {
        return s.replaceAll("\\s+", " ").trim();
    }

    public static String insertSql(SqlMapping mapping, String table, List<String> columns) {
        if (columns == null || columns.isEmpty()) {
            return null;
        }
        String template = mapping.writes().get("insert");
        if (template == null) {
            throw new IllegalArgumentException(
                    "映射 " + mapping.id() + " 没有 writes.insert 模板");
        }
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                placeholders.append(", ");
            }
            placeholders.append("?");
        }
        String sql = template
                .replace("${table}", table)
                .replace("${columns}", String.join(", ", columns))
                .replace("${placeholders}", placeholders.toString());
        if (sql.contains("${")) {
            throw new IllegalArgumentException("writes.insert 模板仍有未替换变量：" + sql);
        }
        return collapse(sql);
    }
}
