package com.l3water.bpmadapter;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;

public final class SchemaMetadata {

    private SchemaMetadata() {
    }

    public static void requireTable(Connection connection, String table, String missingMessage)
            throws SQLException {
        String catalog = currentCatalog(connection);
        String schema = currentSchema(connection);
        if (catalog == null && schema == null) {
            throw new IllegalStateException("数据库连接未选择 catalog/schema，拒绝跨库校验 " + table);
        }
        try (ResultSet rs = connection.getMetaData()
                .getTables(catalog, schema, table, new String[] {"TABLE"})) {
            while (rs.next()) {
                if (table.equalsIgnoreCase(rs.getString("TABLE_NAME"))
                        && "TABLE".equalsIgnoreCase(rs.getString("TABLE_TYPE"))
                        && namespaceMatches(rs, catalog, schema)) {
                    return;
                }
            }
        }
        throw new IllegalStateException(missingMessage);
    }

    public static void requireColumn(Connection connection, String table, String column, String missingMessage)
            throws SQLException {
        String catalog = currentCatalog(connection);
        String schema = currentSchema(connection);
        if (catalog == null && schema == null) {
            throw new IllegalStateException("数据库连接未选择 catalog/schema，拒绝跨库校验 " + table + "." + column);
        }
        try (ResultSet rs = connection.getMetaData()
                .getColumns(catalog, schema, table, column)) {
            while (rs.next()) {
                if (table.equalsIgnoreCase(rs.getString("TABLE_NAME"))
                        && column.equalsIgnoreCase(rs.getString("COLUMN_NAME"))
                        && namespaceMatches(rs, catalog, schema)) {
                    return;
                }
            }
        }
        throw new IllegalStateException(missingMessage);
    }

    private static String currentCatalog(Connection connection) throws SQLException {
        try {
            return clean(connection.getCatalog());
        } catch (SQLFeatureNotSupportedException e) {
            return null;
        }
    }

    private static String currentSchema(Connection connection) throws SQLException {
        try {
            return clean(connection.getSchema());
        } catch (SQLFeatureNotSupportedException e) {
            return null;
        }
    }

    private static boolean namespaceMatches(ResultSet rs, String catalog, String schema) throws SQLException {
        String actualCatalog = clean(rs.getString("TABLE_CAT"));
        String actualSchema = clean(rs.getString("TABLE_SCHEM"));
        if (actualCatalog != null && catalog != null && !catalog.equalsIgnoreCase(actualCatalog)) return false;
        if (actualSchema != null) {
            String expectedSchema = schema != null ? schema : catalog;
            return expectedSchema != null && expectedSchema.equalsIgnoreCase(actualSchema);
        }
        return schema == null && actualCatalog != null && catalog != null
                && catalog.equalsIgnoreCase(actualCatalog);
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
