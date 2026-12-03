package com.l3water.bpmadapter;

import org.junit.jupiter.api.Test;

import com.l3water.bpmadapter.engine.BpmXmlGuard;
import com.l3water.bpmadapter.engine.BpmnProcess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BpmXmlGuardTest {

    private static final String HEADER =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                    + "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\""
                    + " targetNamespace=\"http://l3water.local/bpm\" id=\"d1\">"
                    + "<bpmn:process id=\"p1\" name=\"测试流程\" isExecutable=\"true\">";

    private static final String FOOTER = "</bpmn:process></bpmn:definitions>";

    @Test
    void acceptsMinimalLinearProcess() {
        String xml = HEADER
                + "<bpmn:startEvent id=\"s1\"/><bpmn:userTask id=\"u1\"/>"
                + "<bpmn:endEvent id=\"e1\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"s1\" targetRef=\"u1\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"u1\" targetRef=\"e1\"/>"
                + FOOTER;

        BpmnProcess p = BpmXmlGuard.check(xml, "act-1", "ver-1");

        assertThat(p.startId()).isEqualTo("s1");
        assertThat(p.nodes()).containsKeys("s1", "u1", "e1");
    }

    @Test
    void rejectsMissingStartEvent() {
        String xml = HEADER + "<bpmn:userTask id=\"u1\"/><bpmn:endEvent id=\"e1\"/>" + FOOTER;

        assertThatThrownBy(() -> BpmXmlGuard.check(xml, "act-1", "ver-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("缺少 startEvent");
    }

    @Test
    void rejectsSubProcessAndEvents() {
        String xml = HEADER
                + "<bpmn:startEvent id=\"s1\"/>"
                + "<bpmn:subProcess id=\"sp1\"/>"
                + "<bpmn:intermediateCatchEvent id=\"c1\"/>"
                + "<bpmn:endEvent id=\"e1\"/>"
                + FOOTER;

        assertThatThrownBy(() -> BpmXmlGuard.check(xml, "act-1", "ver-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不支持的节点")
                .hasMessageContaining("subProcess");
    }
}
