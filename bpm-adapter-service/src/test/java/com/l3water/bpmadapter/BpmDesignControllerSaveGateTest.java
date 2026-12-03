package com.l3water.bpmadapter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;

import com.l3water.bpmadapter.admin.BpmDefinitionAdminService;
import com.l3water.bpmadapter.admin.BpmFormBindingService;
import com.l3water.bpmadapter.admin.BpmInstanceAdminService;
import com.l3water.bpmadapter.admin.FormBindingWriteService;
import com.l3water.bpmadapter.engine.BpmDefinitionLoader;
import com.l3water.bpmadapter.web.BpmDesignController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BpmDesignControllerSaveGateTest {

    private static final String HEADER =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                    + "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\""
                    + " targetNamespace=\"http://l3water.local/bpm\" id=\"d1\">"
                    + "<bpmn:process id=\"p1\" name=\"测试流程\" isExecutable=\"true\">";

    private static final String FOOTER = "</bpmn:process></bpmn:definitions>";

    private static final String XML = HEADER
            + "<bpmn:startEvent id=\"s1\"/><bpmn:userTask id=\"u1\"/>"
            + "<bpmn:endEvent id=\"e1\"/>"
            + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"s1\" targetRef=\"u1\"/>"
            + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"u1\" targetRef=\"e1\"/>"
            + FOOTER;

    private BpmDesignController controller(String deployStatus, String disableStatus) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("actDefId", "act-1");
        row.put("deployStatus", deployStatus);
        row.put("disableStatus", disableStatus);
        row.put("xmlHash", "hash-1");
        when(jdbc.queryForList(anyString(), eq("ver-1"))).thenReturn(List.of(row));
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        return new BpmDesignController(jdbc, mock(BpmDefinitionLoader.class),
                mock(BpmDefinitionAdminService.class), mock(BpmInstanceAdminService.class),
                mock(BpmFormBindingService.class), mock(FormBindingWriteService.class));
    }

    private Map<String, Object> save(BpmDesignController c, boolean force) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("xml", XML);
        if (force) {
            body.put("force", Boolean.TRUE);
        }
        return c.saveDefinitionXml("ver-1", body, new MockHttpServletRequest());
    }

    @Test
    void rejectsSaveOnDisabledVersion() {

        Map<String, Object> out = save(controller("1", "0"), true);

        assertThat(out.get("code")).isNotEqualTo(0);
        assertThat(String.valueOf(out.get("msg"))).contains("已停用");
    }

    @Test
    void rejectsSaveOnDeployedVersionWithoutForce() {
        Map<String, Object> out = save(controller("1", "1"), false);

        assertThat(out.get("code")).isNotEqualTo(0);
        assertThat(String.valueOf(out.get("msg"))).contains("已部署");
    }

    @Test
    void allowsSaveOnDeployedVersionWithForce() {
        Map<String, Object> out = save(controller("1", "1"), true);

        assertThat(out.get("code")).isEqualTo(0);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) out.get("data");
        assertThat(data).isNotNull();
        assertThat(data.get("versionId")).isEqualTo("ver-1");
    }

    @Test
    void allowsSaveOnUndeployedVersion() {
        Map<String, Object> out = save(controller("0", "1"), false);

        assertThat(out.get("code")).isEqualTo(0);
    }

    @Test
    void warnsThatRunningInstancesFollowNewDefinitionOnDeployedVersion() {
        Map<String, Object> out = save(controller("1", "1"), true);

        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) out.get("data");
        @SuppressWarnings("unchecked")
        List<String> warnings = (List<String>) data.get("warnings");
        assertThat(warnings).isNotNull();
        assertThat(warnings).anyMatch(w -> w.contains("运行中实例"));
    }
}
