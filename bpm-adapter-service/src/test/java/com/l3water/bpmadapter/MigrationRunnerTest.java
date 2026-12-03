package com.l3water.bpmadapter;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

class MigrationRunnerTest {

    @Test
    void acceptsExistingObjectsWithoutChangingSchemaOrData() throws Exception {
        JdbcTemplate jdbc = jdbcWithMetadata(true, true);

        new MigrationRunner(jdbc).run();

        verify(jdbc, never()).update(anyString());
    }

    @Test
    void stopsStartupWhenDeployLogTableIsMissing() throws Exception {
        JdbcTemplate jdbc = jdbcWithMetadata(false, false);

        assertThatThrownBy(() -> new MigrationRunner(jdbc).run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("已停止启动")
                .hasCauseInstanceOf(IllegalStateException.class)
                .cause().hasMessageContaining("缺少 bpm_version_deploy_log");
    }

    @Test
    void stopsStartupWhenDeploymentIdColumnIsMissing() throws Exception {
        JdbcTemplate jdbc = jdbcWithMetadata(true, false);

        assertThatThrownBy(() -> new MigrationRunner(jdbc).run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("已停止启动")
                .hasCauseInstanceOf(IllegalStateException.class)
                .cause().hasMessageContaining("缺少 bpm_definition_version.ACTDEPLOYID");
    }

    @Test
    void stopsStartupWhenFormBindingTableIsMissing() throws Exception {
        JdbcTemplate jdbc = jdbcWithMetadata(true, true, false);

        assertThatThrownBy(() -> new MigrationRunner(jdbc).run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("已停止启动")
                .cause().hasMessageContaining("缺少 l3_form_binding")
                .hasMessageContaining("db/migration/0.1.0-m0");
    }

    @Test
    void stopsStartupWhenFormBindingObjectIsAView() throws Exception {
        JdbcTemplate jdbc = jdbcWithMetadata(true, true, true, "l3", "VIEW");

        assertThatThrownBy(() -> new MigrationRunner(jdbc).run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("已停止启动")
                .cause().hasMessageContaining("缺少 l3_form_binding");
    }

    @Test
    void stopsStartupWhenFormBindingExistsOnlyInAnotherSchema() throws Exception {
        JdbcTemplate jdbc = jdbcWithMetadata(true, true, true, "other", "TABLE");

        assertThatThrownBy(() -> new MigrationRunner(jdbc).run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("已停止启动")
                .cause().hasMessageContaining("缺少 l3_form_binding");
    }

    @Test
    void stopsStartupWhenConnectionHasNoCurrentNamespace() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        when(jdbc.getDataSource()).thenReturn(dataSource);
        when(dataSource.getConnection()).thenReturn(connection);

        assertThatThrownBy(() -> new MigrationRunner(jdbc).run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("已停止启动")
                .cause().hasMessageContaining("未选择 catalog/schema");
    }

    @Test
    void stopsStartupWhenDatabaseIsUnavailable() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.getDataSource()).thenThrow(new DataAccessResourceFailureException("database unavailable"));

        assertThatThrownBy(() -> new MigrationRunner(jdbc).run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("已停止启动")
                .hasCauseInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test
    void stopsStartupWhenMetadataCheckFails() throws Exception {
        JdbcTemplate jdbc = jdbcWithMetadata(true, true);
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        DatabaseMetaData metadata = mock(DatabaseMetaData.class);
        ResultSet tables = mock(ResultSet.class);
        when(jdbc.getDataSource()).thenReturn(dataSource);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metadata);
        when(connection.getCatalog()).thenReturn("l3");
        when(connection.getSchema()).thenReturn(null);
        when(metadata.getTables(eq("l3"), isNull(), eq("bpm_version_deploy_log"), any())).thenReturn(tables);
        when(tables.next()).thenReturn(true);
        when(tables.getString("TABLE_NAME")).thenReturn("bpm_version_deploy_log");
        when(tables.getString("TABLE_TYPE")).thenReturn("TABLE");
        when(tables.getString("TABLE_SCHEM")).thenReturn("l3");
        when(metadata.getColumns(eq("l3"), isNull(), eq("bpm_definition_version"), eq("ACTDEPLOYID")))
                .thenThrow(new SQLException("permission denied"));

        assertThatThrownBy(() -> new MigrationRunner(jdbc).run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("已停止启动")
                .hasCauseInstanceOf(SQLException.class);
    }

    private JdbcTemplate jdbcWithMetadata(boolean tableExists, boolean columnExists) throws Exception {
        return jdbcWithMetadata(tableExists, columnExists, true);
    }

    private JdbcTemplate jdbcWithMetadata(boolean tableExists, boolean columnExists,
                                          boolean formBindingExists) throws Exception {
        return jdbcWithMetadata(tableExists, columnExists, formBindingExists, "l3", "TABLE");
    }

    private JdbcTemplate jdbcWithMetadata(boolean tableExists, boolean columnExists,
                                          boolean formBindingExists, String formBindingSchema,
                                          String formBindingType) throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        DatabaseMetaData metadata = mock(DatabaseMetaData.class);
        ResultSet tables = mock(ResultSet.class);
        ResultSet columns = mock(ResultSet.class);
        ResultSet formBindingTables = mock(ResultSet.class);
        when(jdbc.getDataSource()).thenReturn(dataSource);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getCatalog()).thenReturn("l3");
        when(connection.getSchema()).thenReturn(null);
        when(connection.getMetaData()).thenReturn(metadata);
        when(metadata.getTables(eq("l3"), isNull(), eq("bpm_version_deploy_log"), any())).thenReturn(tables);
        when(metadata.getTables(eq("l3"), isNull(), eq("l3_form_binding"), any())).thenReturn(formBindingTables);
        when(metadata.getColumns(eq("l3"), isNull(), eq("bpm_definition_version"), eq("ACTDEPLOYID")))
                .thenReturn(columns);
        when(tables.next()).thenReturn(tableExists);
        when(tables.getString("TABLE_NAME")).thenReturn("bpm_version_deploy_log");
        when(tables.getString("TABLE_TYPE")).thenReturn("TABLE");
        when(tables.getString("TABLE_SCHEM")).thenReturn("l3");
        when(columns.next()).thenReturn(columnExists);
        when(columns.getString("TABLE_NAME")).thenReturn("bpm_definition_version");
        when(columns.getString("COLUMN_NAME")).thenReturn("ACTDEPLOYID");
        when(columns.getString("TABLE_SCHEM")).thenReturn("l3");
        when(formBindingTables.next()).thenReturn(formBindingExists, false);
        when(formBindingTables.getString("TABLE_NAME")).thenReturn("l3_form_binding");
        when(formBindingTables.getString("TABLE_TYPE")).thenReturn(formBindingType);
        when(formBindingTables.getString("TABLE_SCHEM")).thenReturn(formBindingSchema);
        return jdbc;
    }
}
