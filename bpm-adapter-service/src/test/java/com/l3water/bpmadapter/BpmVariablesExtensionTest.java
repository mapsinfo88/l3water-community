package com.l3water.bpmadapter;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.l3water.bpmadapter.engine.BpmnProcess;

import static org.assertj.core.api.Assertions.assertThat;

class BpmVariablesExtensionTest {

    private static final String XML_WITH_LISTENERS_AND_VARIABLES = """
            <?xml version="1.0" encoding="utf-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                         xmlns:activiti="http://activiti.org/bpmn"
                         xmlns:l3="urn:l3:bpm:ext">
              <process name="测漏流程" id="actdef-355ace2c-e5c6-def3-1da9-3d811c9c0e94" isExecutable="true">
                <startEvent name="开始" id="StartEvent1"/>
                <userTask name="审批测漏计划" id="UserTask29">
                  <extensionElements>
                    <activiti:taskListener class="com.dhcc.bpm.listener.TaskCreateListener" event="create"/>
                    <activiti:taskListener class="com.dhcc.bpm.listener.TaskAssignListener" event="assignment"/>
                    <activiti:taskListener class="com.dhcc.bpm.listener.TaskCompleteListener" event="complete"/>
                    <activiti:taskListener class="com.dhcc.bpm.listener.TaskDeleteListener" event="delete"/>
                    <l3:variables><l3:variable name="tableName" value="Work_WaterSupply"/></l3:variables>
                  </extensionElements>
                </userTask>
                <endEvent name="结束" id="EndEvent5"/>
                <sequenceFlow id="SequenceFlow41" sourceRef="StartEvent1" targetRef="UserTask29"/>
                <sequenceFlow id="SequenceFlow42" sourceRef="UserTask29" targetRef="EndEvent5"/>
              </process>
            </definitions>
            """;

    @Test
    void 节点变量能被解析出来_且与老监听器共存不影响解析() {
        BpmnProcess proc = BpmnProcess.parse(XML_WITH_LISTENERS_AND_VARIABLES, "PD-1", "V-1");

        Map<String, String> vars = proc.variablesOf("UserTask29");
        assertThat(vars).containsEntry("tableName", "Work_WaterSupply");
    }

    @Test
    void 未配变量的节点返回空而不是null() {
        BpmnProcess proc = BpmnProcess.parse(XML_WITH_LISTENERS_AND_VARIABLES, "PD-1", "V-1");

        assertThat(proc.variablesOf("StartEvent1")).isEmpty();
        assertThat(proc.variablesOf("EndEvent5")).isEmpty();
        assertThat(proc.variablesOf("不存在的节点")).isEmpty();
    }

    @Test
    void 变量名与值里的引号与中文都能原样读出() {
        String xml = XML_WITH_LISTENERS_AND_VARIABLES
                .replace("value=\"Work_WaterSupply\"", "value=\"Work_供水分所\"");
        BpmnProcess proc = BpmnProcess.parse(xml, "PD-1", "V-1");

        assertThat(proc.variablesOf("UserTask29"))
                .containsEntry("tableName", "Work_供水分所");
    }

    @Test
    void 老监听器节点解析后节点清单仍完整() {
        BpmnProcess proc = BpmnProcess.parse(XML_WITH_LISTENERS_AND_VARIABLES, "PD-1", "V-1");

        assertThat(proc.nodes()).containsKeys("StartEvent1", "UserTask29", "EndEvent5");
        assertThat(proc.nameOf("UserTask29")).isEqualTo("审批测漏计划");
    }
}
