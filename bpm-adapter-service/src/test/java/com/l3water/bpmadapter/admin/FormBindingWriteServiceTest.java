package com.l3water.bpmadapter.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.ResultSet;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class FormBindingWriteServiceTest {

    private static JdbcTemplate jdbcWithTable() {
        return jdbcWithTable(true);
    }

    private static JdbcTemplate jdbcWithTable(boolean tableExists) {
        return jdbcWithTable(tableExists, "l3", "TABLE");
    }

    private static JdbcTemplate jdbcWithTable(boolean tableExists, String schema, String type) {
        try {
            JdbcTemplate jdbc = mock(JdbcTemplate.class);
            DataSource ds = mock(DataSource.class);
            java.sql.Connection conn = mock(java.sql.Connection.class);
            java.sql.DatabaseMetaData meta = mock(java.sql.DatabaseMetaData.class);
            ResultSet rs = mock(ResultSet.class);
            when(jdbc.getDataSource()).thenReturn(ds);
            when(ds.getConnection()).thenReturn(conn);
            when(conn.getCatalog()).thenReturn("l3");
            when(conn.getSchema()).thenReturn(null);
            when(conn.getMetaData()).thenReturn(meta);
            when(meta.getTables(eq("l3"), isNull(), eq("l3_form_binding"), any())).thenReturn(rs);
            when(rs.next()).thenReturn(tableExists, false);
            when(rs.getString("TABLE_NAME")).thenReturn("l3_form_binding");
            when(rs.getString("TABLE_TYPE")).thenReturn(type);
            when(rs.getString("TABLE_SCHEM")).thenReturn(schema);
            return jdbc;
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void 空version或node被拒绝() {
        var svc = new FormBindingWriteService(jdbcWithTable());
        assertThatThrownBy(() -> svc.save("", "n1", "work_leak_fill", "alice"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> svc.save("v1", " ", "work_leak_fill", "alice"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 空formId被规范化为空串表示清除绑定() {
        JdbcTemplate jdbc = jdbcWithTable();
        var svc = new FormBindingWriteService(jdbc);
        var view = svc.save("v1", "Task_1", null, "alice");
        assertThat(view.formId()).isEmpty();

        verify(jdbc).update(anyString(),
                org.mockito.ArgumentMatchers.eq("v1::Task_1"),
                org.mockito.ArgumentMatchers.eq("v1"),
                org.mockito.ArgumentMatchers.eq("Task_1"),
                org.mockito.ArgumentMatchers.eq(""),
                org.mockito.ArgumentMatchers.eq("alice"));
    }

    @Test
    void 长键用hash兜底而非截断碰撞() {
        JdbcTemplate jdbc = jdbcWithTable();
        var svc = new FormBindingWriteService(jdbc);
        String longNode = "n".repeat(120);
        var view = svc.save("ver-1", longNode, "work_leak_fill", "alice");
        assertThat(view.nodeId()).isEqualTo(longNode);
        verify(jdbc).update(anyString(),
                org.mockito.ArgumentMatchers.argThat((String id) -> id.length() <= 64),
                any(), any(), any(), any());
    }

    @Test
    void 缺少绑定表时拒绝读取且不执行DDL() {
        JdbcTemplate jdbc = jdbcWithTable(false);
        var svc = new FormBindingWriteService(jdbc);

        assertThatThrownBy(() -> svc.list("v1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("缺少 l3_form_binding")
                .hasMessageContaining("服务不会自动建表");
        verify(jdbc, never()).update(anyString());
    }

    @Test
    void 同名视图不能代替真实绑定表() {
        JdbcTemplate jdbc = jdbcWithTable(true, "l3", "VIEW");
        var svc = new FormBindingWriteService(jdbc);

        assertThatThrownBy(() -> svc.list("v1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("缺少 l3_form_binding");
        verify(jdbc, never()).update(anyString());
    }

    @Test
    void 同名异库表不能代替当前库绑定表() {
        JdbcTemplate jdbc = jdbcWithTable(true, "other", "TABLE");
        var svc = new FormBindingWriteService(jdbc);

        assertThatThrownBy(() -> svc.save("v1", "n1", "demo-form", "alice"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("缺少 l3_form_binding");
        verify(jdbc, never()).update(anyString());
    }

    @Test
    void 元数据校验失败时拒绝继续() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DataSource ds = mock(DataSource.class);
        when(jdbc.getDataSource()).thenReturn(ds);
        when(ds.getConnection()).thenThrow(new java.sql.SQLException("permission denied"));
        var svc = new FormBindingWriteService(jdbc);

        assertThatThrownBy(() -> svc.list("v1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("无法校验 l3_form_binding")
                .hasCauseInstanceOf(java.sql.SQLException.class);
        verify(jdbc, never()).update(anyString());
    }

}
