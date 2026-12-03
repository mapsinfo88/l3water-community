package com.l3water.connector.jdbc;

import com.l3water.connector.WorkListQuery;
import com.l3water.connector.WorkOrderConnector;
import com.l3water.connector.mapping.SqlMapping;
import com.l3water.connector.mapping.SqlMappingCompiler;
import com.l3water.connector.mapping.WorkListSqlCompiler;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class JdbcWorkOrderConnector implements WorkOrderConnector {

    private final SqlMapping mapping;
    private final DataSource dataSource;

    public JdbcWorkOrderConnector(SqlMapping mapping, DataSource dataSource) {
        this.mapping = mapping;
        this.dataSource = dataSource;
    }

    @Override
    public List<Map<String, Object>> list(String domain, WorkListQuery query) {
        SqlMappingCompiler.CompiledSql compiled = WorkListSqlCompiler.listQuery(mapping, domain, query);
        try (Connection cn = dataSource.getConnection();
             PreparedStatement ps = cn.prepareStatement(compiled.sql())) {
            bind(ps, compiled.args());
            try (ResultSet rs = ps.executeQuery()) {
                return rows(rs);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("工单列表查询失败（domain=" + domain + "）", e);
        }
    }

    @Override
    public long count(String domain, WorkListQuery query) {
        SqlMappingCompiler.CompiledSql compiled = WorkListSqlCompiler.countQuery(mapping, domain, query);
        try (Connection cn = dataSource.getConnection();
             PreparedStatement ps = cn.prepareStatement(compiled.sql())) {
            bind(ps, compiled.args());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("工单计数失败（domain=" + domain + "）", e);
        }
    }

    @Override
    public Map<String, Object> detail(String domain, String id) {
        SqlMappingCompiler.CompiledSql compiled = WorkListSqlCompiler.detailQuery(mapping, domain, id);
        try (Connection cn = dataSource.getConnection();
             PreparedStatement ps = cn.prepareStatement(compiled.sql())) {
            bind(ps, compiled.args());
            try (ResultSet rs = ps.executeQuery()) {
                List<Map<String, Object>> all = rows(rs);
                return all.isEmpty() ? null : all.get(0);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("工单详情查询失败（domain=" + domain + "）", e);
        }
    }

    private static void bind(PreparedStatement ps, List<Object> args) throws SQLException {
        for (int i = 0; i < args.size(); i++) {
            ps.setObject(i + 1, args.get(i));
        }
    }

    private static List<Map<String, Object>> rows(ResultSet rs) throws SQLException {
        ResultSetMetaData md = rs.getMetaData();
        int n = md.getColumnCount();
        List<Map<String, Object>> out = new ArrayList<>();
        while (rs.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 1; i <= n; i++) {
                row.put(md.getColumnLabel(i), rs.getObject(i));
            }
            out.add(row);
        }
        return out;
    }
}
