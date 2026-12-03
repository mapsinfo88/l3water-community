package com.l3water.bpmadapter.engine;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

public final class BpmnCapabilities {

    public static final List<String> SUPPORTED_NODES =
            List.of("startEvent", "userTask", "exclusiveGateway", "inclusiveGateway", "parallelGateway", "endEvent");

    private static final List<String> EXPLICIT_UNSUPPORTED = List.of(
            "subProcess", "adHocSubProcess", "transaction", "callActivity",
            "multiInstanceLoopCharacteristics", "complexBehaviorDefinition");

    private BpmnCapabilities() {
    }

    public static List<Map<String, String>> unsupported(String xml) {
        List<Map<String, String>> out = new ArrayList<>();
        Document doc = parse(xml);
        NodeList all = doc.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Node n = all.item(i);
            if (!(n instanceof Element)) {
                continue;
            }
            Element e = (Element) n;
            String ln = BpmnProcess.localName(e);
            if (!isUnsupported(ln)) {
                continue;
            }
            Map<String, String> m = new LinkedHashMap<>();
            m.put("type", ln);
            m.put("id", e.getAttribute("id"));
            m.put("name", e.getAttribute("name"));
            out.add(m);
        }
        return out;
    }

    public static List<String> warnings(String xml) {
        List<String> out = new ArrayList<>();
        List<String> forkIds = new ArrayList<>();
        Document doc = parse(xml);
        Map<String, Integer> outgoing = new LinkedHashMap<>();
        Map<String, Integer> incoming = new LinkedHashMap<>();
        NodeList all = doc.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Node n = all.item(i);
            if (!(n instanceof Element)) {
                continue;
            }
            Element e = (Element) n;
            if (!"sequenceFlow".equals(BpmnProcess.localName(e))) {
                continue;
            }
            String s = e.getAttribute("sourceRef");
            String t = e.getAttribute("targetRef");
            if (s != null && !s.isEmpty()) {
                outgoing.merge(s, 1, Integer::sum);
            }
            if (t != null && !t.isEmpty()) {
                incoming.merge(t, 1, Integer::sum);
            }
        }
        for (int i = 0; i < all.getLength(); i++) {
            Node n = all.item(i);
            if (!(n instanceof Element)) {
                continue;
            }
            Element e = (Element) n;
            String ln = BpmnProcess.localName(e);
            String id = e.getAttribute("id");
            int outN = outgoing.getOrDefault(id, 0);
            if (("inclusiveGateway".equals(ln) || "parallelGateway".equals(ln)) && outN > 1) {
                forkIds.add(id + "（" + label(e) + "，" + outN + " 出）");
            }
            boolean needsOut = "startEvent".equals(ln) || "userTask".equals(ln)
                    || "exclusiveGateway".equals(ln) || "inclusiveGateway".equals(ln)
                    || "parallelGateway".equals(ln);
            if (needsOut && outN == 0) {
                out.add("节点 " + id + "（" + ln + " " + label(e) + "）没有出口流，流程推进到此处会报错");
            }
        }
        if (forkIds.size() > 1) {
            out.add("检测到 " + forkIds.size() + " 个并行/包容分叉 " + forkIds
                    + "：当前只支持**单层并行**，分支内再分叉（嵌套）会在运行时抛错。"
                    + "若这些分叉是先后串联（前一个已汇合），不受影响");
        }
        return out;
    }

    public static Map<String, Object> describe() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("engine", "l3-mini-bpmn");
        m.put("level", "L4-1（单层并行）");
        m.put("supportedNodes", SUPPORTED_NODES);
        Map<String, String> semantics = new LinkedHashMap<>();
        semantics.put("startEvent", "流程唯一入口，必须有且仅有一个（取 <process> 直接子元素里的第一个）");
        semantics.put("userTask", "用户任务，推进时生成待办；并行时会有多条待办同时存在");
        semantics.put("exclusiveGateway", "排他网关：按 sequenceFlow 的 conditionExpression 取第一条命中分支，"
                + "都不命中则走无条件默认流；都不满足则报错");
        semantics.put("inclusiveGateway", "包容网关：分叉时**取所有条件为真的出口并行执行**（都不真则走默认流）；"
                + "汇合时等**所有 token** 到齐再继续");
        semantics.put("parallelGateway", "并行网关：分叉时**全部出口并行执行**（不看条件）；汇合时等所有 token 到齐再继续");
        semantics.put("endEvent", "结束事件：该 token 结束；实例内所有 token 都结束才关闭实例");
        m.put("nodeSemantics", semantics);
        List<String> rejected = new ArrayList<>(EXPLICIT_UNSUPPORTED);
        rejected.add("其它 Task 类型（serviceTask/scriptTask/sendTask/receiveTask/manualTask/businessRuleTask/task）");
        rejected.add("中间事件与边界事件（intermediateCatchEvent/intermediateThrowEvent/boundaryEvent）");
        rejected.add("其它网关（eventBasedGateway/complexGateway）");
        rejected.add("所有事件定义（*EventDefinition：message/timer/signal/error/terminate/…）");
        m.put("rejectedNodes", rejected);
        Map<String, String> limits = new LinkedHashMap<>();
        limits.put("parallel", "只支持**单层并行**：分支内再分叉（嵌套）会在运行时抛错；先后串联的多个并行块不受影响");
        limits.put("multiToken", "并行分叉后一次 complete 可能产生多个后续任务；响应里 taskId 取第一个，taskIds/tasks 为完整列表");
        m.put("limits", limits);
        Map<String, String> cond = new LinkedHashMap<>();
        cond.put("supported", "${var==\"字面量\"} / ${var!='字面量'} / ${var==123}");
        cond.put("unsupported", "&&、||、函数调用、括号运算等一律不支持；识别不了的表达式按 false 处理（fail-closed）");
        m.put("conditionExpression", cond);
        m.put("maxXmlBytes", 5 * 1024 * 1024);
        return m;
    }

    private static boolean isUnsupported(String ln) {
        if (ln.endsWith("EventDefinition")) {
            return true;
        }
        if (EXPLICIT_UNSUPPORTED.contains(ln)) {
            return true;
        }
        if (ln.endsWith("Task")) {
            return !"userTask".equals(ln);
        }
        if (ln.endsWith("Event")) {
            return !"startEvent".equals(ln) && !"endEvent".equals(ln);
        }
        if (ln.endsWith("Gateway")) {
            return !"exclusiveGateway".equals(ln) && !"inclusiveGateway".equals(ln)
                    && !"parallelGateway".equals(ln);
        }
        return false;
    }

    private static String label(Element e) {
        String name = e.getAttribute("name");
        return name == null || name.isEmpty() ? "未命名" : name;
    }

    private static Document parse(String xml) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            DocumentBuilder b = f.newDocumentBuilder();
            Document doc = b.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            doc.getDocumentElement().normalize();
            return doc;
        } catch (Exception e) {
            throw new IllegalStateException("BPMN 解析失败: " + e.getMessage(), e);
        }
    }
}
