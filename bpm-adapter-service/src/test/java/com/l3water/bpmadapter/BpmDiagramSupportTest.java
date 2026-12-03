package com.l3water.bpmadapter;

import org.junit.jupiter.api.Test;

import com.l3water.bpmadapter.engine.BpmDiagramSupport;

import static org.assertj.core.api.Assertions.assertThat;

class BpmDiagramSupportTest {

    private static final String SKELETON = """
            <?xml version="1.0" encoding="UTF-8"?>
            <bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL" targetNamespace="http://l3water.local/bpm" id="Definitions_proc_1">
              <bpmn:process id="proc_1" name="test" isExecutable="true">
                <bpmn:startEvent id="start_1" name="开始"/>
                <bpmn:userTask id="task_1" name="办理"/>
                <bpmn:endEvent id="end_1" name="结束"/>
                <bpmn:sequenceFlow id="flow_1" sourceRef="start_1" targetRef="task_1"/>
                <bpmn:sequenceFlow id="flow_2" sourceRef="task_1" targetRef="end_1"/>
              </bpmn:process>
            </bpmn:definitions>
            """;

    @Test
    void 骨架XML本身没有图形段() {
        assertThat(BpmDiagramSupport.hasDiagram(SKELETON)).isFalse();
    }

    @Test
    void 补全后含图形段且节点与连线都有形状() {
        String xml = BpmDiagramSupport.ensureDiagram(
                BpmDiagramSupport.ensureNamespaces(SKELETON));

        assertThat(BpmDiagramSupport.hasDiagram(xml)).isTrue();

        assertThat(xml).contains("BPMNShape_start_1");
        assertThat(xml).contains("BPMNShape_task_1");
        assertThat(xml).contains("BPMNShape_end_1");

        assertThat(xml).contains("BPMNEdge_flow_1");
        assertThat(xml).contains("BPMNEdge_flow_2");
        assertThat(xml.split("omgdi:waypoint", -1).length - 1).isEqualTo(4);
    }

    @Test
    void 补全后命名空间齐备_可被bpmnJs识别() {
        String xml = BpmDiagramSupport.ensureDiagram(
                BpmDiagramSupport.ensureNamespaces(SKELETON));

        assertThat(xml).contains("xmlns:bpmndi=\"http://www.omg.org/spec/BPMN/20100524/DI\"");
        assertThat(xml).contains("xmlns:omgdc=\"http://www.omg.org/spec/DD/20100524/DC\"");
        assertThat(xml).contains("xmlns:omgdi=\"http://www.omg.org/spec/DD/20100524/DI\"");

        assertThat(xml.indexOf("BPMNDiagram")).isLessThan(xml.indexOf("</bpmn:definitions>"));

        assertThat(xml).contains("bpmnElement=\"proc_1\"");
        assertThat(xml).doesNotContain("_l3_process_");
    }

    @Test
    void 已有图形段的XML不覆盖图形_但可补齐缺失的命名空间() {
        String withDiagram = SKELETON.replace(
                "</bpmn:definitions>",
                "  <bpmndi:BPMNDiagram id=\"BPMNDiagram_x\">\n"
                        + "    <bpmndi:BPMNPlane id=\"BPMNPlane_x\" bpmnElement=\"proc_1\"/>\n"
                        + "  </bpmndi:BPMNDiagram>\n"
                        + "</bpmn:definitions>");

        assertThat(BpmDiagramSupport.hasDiagram(withDiagram)).isTrue();

        assertThat(BpmDiagramSupport.ensureDiagram(withDiagram)).isEqualTo(withDiagram);

        String withNs = BpmDiagramSupport.ensureNamespaces(withDiagram);
        assertThat(withNs).contains("xmlns:bpmndi=\"http://www.omg.org/spec/BPMN/20100524/DI\"");

        assertThat(BpmDiagramSupport.ensureNamespaces(withNs)).isEqualTo(withNs);
    }

    @Test
    void 空值与无节点XML安全返回() {
        assertThat(BpmDiagramSupport.ensureDiagram(null)).isNull();
        assertThat(BpmDiagramSupport.ensureDiagram("")).isEmpty();
        assertThat(BpmDiagramSupport.hasDiagram(null)).isFalse();

        String noNode = "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\"/>";
        assertThat(BpmDiagramSupport.ensureDiagram(noNode)).isEqualTo(noNode);
    }

    @Test
    void 网关分支的节点也能补出形状() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL">
                  <process id="p1">
                    <startEvent id="s1"/>
                    <exclusiveGateway id="g1"/>
                    <userTask id="t1"/>
                    <userTask id="t2"/>
                    <endEvent id="e1"/>
                    <sequenceFlow id="f1" sourceRef="s1" targetRef="g1"/>
                    <sequenceFlow id="f2" sourceRef="g1" targetRef="t1"/>
                    <sequenceFlow id="f3" sourceRef="g1" targetRef="t2"/>
                    <sequenceFlow id="f4" sourceRef="t1" targetRef="e1"/>
                  </process>
                </definitions>
                """;

        String out = BpmDiagramSupport.ensureDiagram(BpmDiagramSupport.ensureNamespaces(xml));

        assertThat(BpmDiagramSupport.hasDiagram(out)).isTrue();
        assertThat(out).contains("BPMNShape_g1");
        assertThat(out).contains("BPMNShape_t1");
        assertThat(out).contains("BPMNShape_t2");
        assertThat(out).contains("BPMNShape_e1");

        assertThat(out).contains("BPMNShape_s1");
    }
}
