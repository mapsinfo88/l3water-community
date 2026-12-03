package com.l3water.bpmadapter;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.l3water.bpmadapter.engine.BpmnProcess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BpmnProcessTest {

    private static final String XML = """
            <?xml version="1.0" encoding="utf-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                         xmlns:activiti="http://activiti.org/bpmn">
              <process name="测漏流程" id="actdef-355ace2c-e5c6-def3-1da9-3d811c9c0e94" isExecutable="true">
                <extensionElements>
                  <activiti:executionListener class="com.dhcc.bpm.listener.StartEventListener" event="start"/>
                </extensionElements>
                <startEvent name="开始" id="StartEvent1"/>
                <userTask name="添加、修改、删除测漏计划" id="UserTask27"/>
                <userTask name="审批测漏计划" id="UserTask29"/>
                <userTask name="生成任务单" id="UserTask31"/>
                <exclusiveGateway name="分支" id="ExclusiveGateway37"/>
                <endEvent name="结束" id="EndEvent25"/>
                <sequenceFlow id="SequenceFlow41" sourceRef="StartEvent1" targetRef="UserTask27"/>
                <sequenceFlow id="SequenceFlow42" sourceRef="UserTask27" targetRef="ExclusiveGateway37"/>
                <sequenceFlow id="SequenceFlow43" sourceRef="ExclusiveGateway37" targetRef="EndEvent25">
                  <conditionExpression xsi:type="tFormalExpression"><![CDATA[${leakAction=="-1"}]]></conditionExpression>
                </sequenceFlow>
                <sequenceFlow id="SequenceFlow44" sourceRef="ExclusiveGateway37" targetRef="UserTask29">
                  <conditionExpression xsi:type="tFormalExpression"><![CDATA[${leakAction=="2"}]]></conditionExpression>
                </sequenceFlow>
                <sequenceFlow id="SequenceFlow46" sourceRef="UserTask29" targetRef="UserTask31"/>
              </process>
            </definitions>
            """;

    @Test
    void parsesNodesAndFlows() {
        BpmnProcess p = BpmnProcess.parse(XML, "PD-1", "V-1");

        assertThat(p.name).isEqualTo("测漏流程");
        assertThat(p.processKey).isEqualTo("actdef-355ace2c-e5c6-def3-1da9-3d811c9c0e94");
        assertThat(p.procDefId).isEqualTo("PD-1");
        assertThat(p.startId()).isEqualTo("StartEvent1");
        assertThat(p.nodes()).containsEntry("UserTask27", "userTask")
                .containsEntry("ExclusiveGateway37", "exclusiveGateway")
                .containsEntry("EndEvent25", "endEvent");
        assertThat(p.outgoing("UserTask27")).hasSize(1);
        assertThat(p.outgoing("ExclusiveGateway37")).hasSize(2);
        assertThat(p.outgoing("ExclusiveGateway37").get(0).condition).contains("leakAction==");

        assertThat(p.outgoing("StartEvent1").get(0).condition).isNull();
    }

    @Test
    void conditionEvaluatesLikeOldEngine() {
        Map<String, Object> delete = Map.of("leakAction", "-1");
        Map<String, Object> submit = Map.of("leakAction", "2");
        Map<String, Object> empty = Map.of();

        assertThat(BpmnProcess.conditionTrue("${leakAction==\"-1\"}", delete)).isTrue();
        assertThat(BpmnProcess.conditionTrue("${leakAction==\"-1\"}", submit)).isFalse();
        assertThat(BpmnProcess.conditionTrue("${leakAction=='2'}", submit)).isTrue();

        assertThat(BpmnProcess.conditionTrue("${leakAction==\"-1\"}", empty)).isFalse();

        assertThat(BpmnProcess.conditionTrue(null, empty)).isTrue();

        assertThat(BpmnProcess.conditionTrue("${a > b && c}", empty)).isFalse();

        assertThat(BpmnProcess.conditionTrue("${taskStatus==2}", Map.of("taskStatus", 2))).isTrue();
    }

    @Test
    void rejectsNonBpmn() {
        assertThatThrownBy(() -> BpmnProcess.parse("<html><body>not bpmn</body></html>", "PD", "V"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void parsesAssigneeFromExtensionElements() {
        String xml = "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\""
                + " xmlns:l3=\"http://l3water.local/bpm\" id=\"d1\">"
                + "<bpmn:process id=\"p1\" name=\"T\"><bpmn:startEvent id=\"s1\"/>"
                + "<bpmn:userTask id=\"u1\" name=\"办理\"><bpmn:extensionElements>"
                + "<l3:assignee type=\"group\" value=\"g-1\"/></bpmn:extensionElements></bpmn:userTask>"
                + "<bpmn:userTask id=\"u2\" name=\"未配置\"/>"
                + "<bpmn:endEvent id=\"e1\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"s1\" targetRef=\"u1\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"u1\" targetRef=\"u2\"/>"
                + "<bpmn:sequenceFlow id=\"f3\" sourceRef=\"u2\" targetRef=\"e1\"/>"
                + "</bpmn:process></bpmn:definitions>";

        BpmnProcess p = BpmnProcess.parse(xml, "PD", "V");

        assertThat(p.assigneeOf("u1")).isNotNull();
        assertThat(p.assigneeOf("u1").type).isEqualTo("group");
        assertThat(p.assigneeOf("u1").value).isEqualTo("g-1");
        assertThat(p.assigneeOf("u2")).isNull();
    }

    @Test
    void parsesCountersignAndValidates() {
        String xml = "<bpmn:definitions xmlns:bpmn=\"http://www.omg.org/spec/BPMN/20100524/MODEL\""
                + " xmlns:l3=\"http://l3water.local/bpm\" id=\"d1\">"
                + "<bpmn:process id=\"p1\" name=\"T\"><bpmn:startEvent id=\"s1\"/>"
                + "<bpmn:userTask id=\"u1\" name=\"三人会签\"><bpmn:extensionElements>"
                + "<l3:countersign mode=\"all\" type=\"user\" value=\"a,b,c\"/>"
                + "</bpmn:extensionElements></bpmn:userTask>"
                + "<bpmn:userTask id=\"u2\" name=\"比例会签\"><bpmn:extensionElements>"
                + "<l3:countersign mode=\"ratio\" ratio=\"0.5\" type=\"user\" value=\"a,b,c\"/>"
                + "</bpmn:extensionElements></bpmn:userTask>"
                + "<bpmn:userTask id=\"u3\" name=\"单人\"/>"
                + "<bpmn:endEvent id=\"e1\"/>"
                + "<bpmn:sequenceFlow id=\"f1\" sourceRef=\"s1\" targetRef=\"u1\"/>"
                + "<bpmn:sequenceFlow id=\"f2\" sourceRef=\"u1\" targetRef=\"u2\"/>"
                + "<bpmn:sequenceFlow id=\"f3\" sourceRef=\"u2\" targetRef=\"u3\"/>"
                + "<bpmn:sequenceFlow id=\"f4\" sourceRef=\"u3\" targetRef=\"e1\"/>"
                + "</bpmn:process></bpmn:definitions>";

        BpmnProcess p = BpmnProcess.parse(xml, "PD", "V");

        assertThat(p.countersignOf("u1").mode).isEqualTo("all");
        assertThat(p.countersignOf("u1").signers).containsExactly("a", "b", "c");
        assertThat(p.countersignOf("u1").required()).isEqualTo(3);
        assertThat(p.countersignOf("u1").problem()).isNull();

        assertThat(p.countersignOf("u2").required()).isEqualTo(2);
        assertThat(p.countersignOf("u3")).isNull();

        assertThat(new BpmnProcess.CountersignRule("all", "", "user", "a").problem()).contains("至少需要 2 名");
        assertThat(new BpmnProcess.CountersignRule("ratio", "1.5", "user", "a,b").problem()).contains("ratio");
        assertThat(new BpmnProcess.CountersignRule("all", "", "group", "g1,g2").problem()).contains("type");
        assertThat(new BpmnProcess.CountersignRule("any", "", "user", "a,b").problem()).contains("mode");
    }
}
