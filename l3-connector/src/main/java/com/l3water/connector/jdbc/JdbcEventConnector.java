package com.l3water.connector.jdbc;

import com.l3water.connector.DataSourceDescriptor;
import com.l3water.connector.EventConnector;
import com.l3water.connector.EventQuery;
import com.l3water.connector.mapping.SqlMapping;
import com.l3water.connector.mapping.SqlMappingCompiler;
import com.l3water.domain.event.Event;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class JdbcEventConnector implements EventConnector {

    private final SqlMapping mapping;
    private final DataSource dataSource;

    public JdbcEventConnector(SqlMapping mapping, DataSource dataSource) {
        this.mapping = mapping;
        this.dataSource = dataSource;
    }

    @Override
    public boolean supports(DataSourceDescriptor descriptor) {
        return descriptor != null && mapping.source().datasource().equals(descriptor.name());
    }

    @Override
    public List<Event> search(EventQuery query) {
        SqlMappingCompiler.CompiledSql compiled = SqlMappingCompiler.listQuery(mapping, query);
        try (Connection cn = dataSource.getConnection();
             PreparedStatement ps = cn.prepareStatement(compiled.sql())) {
            bind(ps, compiled.args());
            try (ResultSet rs = ps.executeQuery()) {
                Map<String, Integer> idx = indexByLabel(rs.getMetaData());
                List<Event> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(com.l3water.connector.EventRowMapperAccess.map(rs, idx));
                }
                return out;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "事件查询失败（mapping=" + mapping.id() + " v" + mapping.version() + "）", e);
        }
    }

    @Override
    public long count(EventQuery query) {
        SqlMappingCompiler.CompiledSql compiled = SqlMappingCompiler.countQuery(mapping, query);
        try (Connection cn = dataSource.getConnection();
             PreparedStatement ps = cn.prepareStatement(compiled.sql())) {
            bind(ps, compiled.args());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("事件计数失败（mapping=" + mapping.id() + "）", e);
        }
    }

    private static void bind(PreparedStatement ps, List<Object> args) throws SQLException {
        for (int i = 0; i < args.size(); i++) {
            ps.setObject(i + 1, args.get(i));
        }
    }

    private static Map<String, Integer> indexByLabel(ResultSetMetaData md) throws SQLException {
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            String label = md.getColumnLabel(i);
            if (label != null) {
                idx.putIfAbsent(label.toLowerCase(Locale.ROOT), i);
            }
        }
        return idx;
    }
}
