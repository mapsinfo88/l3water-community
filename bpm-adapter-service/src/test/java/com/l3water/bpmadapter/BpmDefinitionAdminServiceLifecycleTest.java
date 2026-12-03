package com.l3water.bpmadapter;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import com.l3water.bpmadapter.admin.BpmDefinitionAdminService;
import com.l3water.bpmadapter.engine.BpmDefinitionLoader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BpmDefinitionAdminServiceLifecycleTest {

    private JdbcTemplate jdbc;
    private BpmDefinitionAdminService service() {
        jdbc = mock(JdbcTemplate.class);
        return new BpmDefinitionAdminService(jdbc, mock(BpmDefinitionLoader.class));
    }

    @Test
    void firstVersionIsUndeployedDraft() {
        BpmDefinitionAdminService svc = service();
        svc.createDefinition(Map.of("subject", "测试流程"), "user-1");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc, atLeastOnce()).update(sql.capture(), any(Object[].class));
        String insertVersion = sql.getAllValues().stream()
                .filter(s -> s.contains("insert into bpm_definition_version"))
                .findFirst().orElse("");
        assertThat(insertVersion)
                .as("首版必须是未部署草稿（对齐老系统：部署发生在画图之后的显式动作）")
                .contains("'0'");
        assertThat(insertVersion).doesNotContain("'1', ?, ?, '1'");
    }

    @Test
    void createDefinitionDoesNotBindStartupVersion() {
        BpmDefinitionAdminService svc = service();
        svc.createDefinition(Map.of("subject", "测试流程"), "user-1");

        verify(jdbc, never()).update(contains("bpm_definition_binding"), any(Object[].class));
    }

    private void stubDefinitionRow(String disableStatus) {
        when(jdbc.queryForList(anyString(), eq("def-1"))).thenReturn(List.of(
                Map.of("DEFID", "def-1", "SUBJECT", "测试流程", "DISABLESTATUS", disableStatus)));
    }

    @Test
    void disableDefinitionCascadesVersionsToZero() {
        BpmDefinitionAdminService svc = service();
        stubDefinitionRow("1");
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(2);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("def-1"))).thenReturn(0);

        Map<String, Object> out = svc.setDefinitionStatus("def-1", "0");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc, atLeastOnce()).update(sql.capture(), any(Object[].class));
        assertThat(sql.getAllValues()).anyMatch(s ->
                s.contains("update bpm_definition_version set DISABLESTATUS = '0'"));
        assertThat(out.get("affectedVersions")).isEqualTo(2);
    }

    @Test
    void enableDefinitionCascadesVersionsToOne() {

        BpmDefinitionAdminService svc = service();
        stubDefinitionRow("0");

        Map<String, Object> out = svc.setDefinitionStatus("def-1", "1");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc, atLeastOnce()).update(sql.capture(), any(Object[].class));
        assertThat(sql.getAllValues()).anyMatch(s ->
                s.contains("update bpm_definition_version set DISABLESTATUS = '1'"));
        assertThat(sql.getAllValues()).anyMatch(s ->
                s.contains("update bpm_definition set DISABLESTATUS = ?"));
        assertThat(out.get("disableStatus")).isEqualTo("1");
    }
}
