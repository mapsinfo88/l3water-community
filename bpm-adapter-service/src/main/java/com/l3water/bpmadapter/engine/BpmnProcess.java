package com.l3water.bpmadapter.engine;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

public class BpmnProcess {

    public final String processKey;

    public final String name;

    public final String procDefId;

    public final String versionId;

    public static class Flow {
        public final String id;
        public final String target;
        public final String condition;

        Flow(String id, String target, String condition) {
            this.id = id;
            this.target = target;
            this.condition = condition;
        }
    }

    private final Map<String, String> nodeTypes = new LinkedHashMap<>();
    private final Map<String, String> nodeNames = new LinkedHashMap<>();
    private final Map<String, List<Flow>> outgoing = new LinkedHashMap<>();

    private final Map<String, Integer> incomingCount = new LinkedHashMap<>();

    private final Map<String, AssigneeRule> assignees = new LinkedHashMap<>();

    private final Map<String, CountersignRule> countersigns = new LinkedHashMap<>();

    private final Map<String, Map<String, String>> nodeVariables = new LinkedHashMap<>();

    private final Map<String, OverdueRule> overdues = new LinkedHashMap<>();
    private String startId;

    public static class AssigneeRule {
        public final String type;
        public final String value;

        public AssigneeRule(String type, String value) {
            this.type = type == null ? "" : type.trim().toLowerCase();
            this.value = value == null ? "" : value.trim();
        }

        public boolean isValid() {
            if ("starter".equals(type)) {
                return true;
            }
            if ("user".equals(type) || "group".equals(type)) {
                return !value.isEmpty();
            }
            return false;
        }
    }

    public static class CountersignRule {

        public final String mode;

        public final double ratio;
        public final String type;
        public final List<String> signers;

        public CountersignRule(String mode, String ratioText, String type, String value) {
            this.mode = mode == null || mode.isBlank() ? "all" : mode.trim().toLowerCase();
            double r = 0.5;
            if (ratioText != null && !ratioText.isBlank()) {
                try {
                    r = Double.parseDouble(ratioText.trim());
                } catch (NumberFormatException e) {
                    r = -1;
                }
            }
            this.ratio = r;
            this.type = type == null || type.isBlank() ? "user" : type.trim().toLowerCase();
            List<String> list = new ArrayList<>();
            if (value != null) {
                for (String s : value.split(",")) {
                    if (!s.isBlank()) {
                        list.add(s.trim());
                    }
                }
            }
            this.signers = list;
        }

        public int required() {
            if (!"ratio".equals(mode)) {
                return signers.size();
            }
            int n = signers.size();
            return Math.max(1, (int) Math.ceil(ratio * n));
        }

        public String problem() {
            if (!"all".equals(mode) && !"ratio".equals(mode)) {
                return "mode 只能是 all 或 ratio";
            }
            if (!"user".equals(type)) {
                return "type 目前只支持 user（会签必须能确定应签人数）";
            }
            if (signers.size() < 2) {
                return "会签至少需要 2 名签署人，当前 " + signers.size() + " 名";
            }
            if ("ratio".equals(mode) && (ratio <= 0 || ratio > 1)) {
                return "ratio 必须在 0 到 1 之间（例如 0.5 表示过半）";
            }
            return null;
        }
    }

    public CountersignRule countersignOf(String nodeId) {
        return countersigns.get(nodeId);
    }

    public Map<String, CountersignRule> countersigns() {
        return countersigns;
    }

    public Map<String, String> variablesOf(String nodeId) {
        Map<String, String> vars = nodeVariables.get(nodeId);
        return vars == null ? Map.of() : vars;
    }

    public OverdueRule overdueOf(String nodeId) {
        return overdues.get(nodeId);
    }

    public static class OverdueRule {
        public final int days;
        public final List<String> users;

        public OverdueRule(int days, String usersText) {
            this.days = days;
            List<String> list = new ArrayList<>();
            if (usersText != null) {
                for (String s : usersText.split(",")) {
                    if (!s.isBlank()) {
                        list.add(s.trim());
                    }
                }
            }
            this.users = list;
        }
    }

    public int inDegree(String nodeId) {        return incomingCount.getOrDefault(nodeId, 0);
    }

    public BpmnProcess(String processKey, String name, String procDefId, String versionId) {
        this.processKey = processKey;
        this.name = name;
        this.procDefId = procDefId;
        this.versionId = versionId;
    }

    public String startId() {
        return startId;
    }

    public String typeOf(String nodeId) {
        return nodeTypes.get(nodeId);
    }

    public String nameOf(String nodeId) {
        return nodeNames.getOrDefault(nodeId, nodeId);
    }

    public List<Flow> outgoing(String nodeId) {
        return outgoing.getOrDefault(nodeId, List.of());
    }

    public AssigneeRule assigneeOf(String nodeId) {
        return assignees.get(nodeId);
    }

    public Map<String, AssigneeRule> assignees() {
        return assignees;
    }

    public Map<String, String> nodes() {
        return nodeTypes;
    }

    public static BpmnProcess parse(String xml, String procDefId, String versionId) {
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

            Element process = firstByLocalName(doc, "process");
            if (process == null) {
                throw new IllegalStateException("BPMN 中没有 <process> 节点");
            }
            BpmnProcess p = new BpmnProcess(process.getAttribute("id"), process.getAttribute("name"),
                    procDefId, versionId);

            NodeList all = doc.getElementsByTagName("*");
            List<Element> flowElems = new ArrayList<>();
            for (int i = 0; i < all.getLength(); i++) {
                Node n = all.item(i);
                if (!(n instanceof Element)) {
                    continue;
                }
                Element e = (Element) n;
                String ln = localName(e);
                if ("sequenceFlow".equals(ln)) {
                    flowElems.add(e);
                    continue;
                }
                if (!isFlowNode(ln) || !isDirectChildOfProcess(e)) {
                    continue;
                }
                String id = e.getAttribute("id");
                if (id == null || id.isEmpty()) {
                    continue;
                }
                p.nodeTypes.put(id, ln);
                p.nodeNames.put(id, e.getAttribute("name"));
                if ("userTask".equals(ln)) {
                    AssigneeRule rule = readAssignee(e);
                    if (rule != null && rule.isValid()) {
                        p.assignees.put(id, rule);
                    }
                    CountersignRule cs = readCountersign(e);
                    if (cs != null) {
                        p.countersigns.put(id, cs);
                    }
                    Map<String, String> vars = readVariables(e);
                    if (!vars.isEmpty()) {
                        p.nodeVariables.put(id, vars);
                    }
                    OverdueRule overdue = readOverdue(e);
                    if (overdue != null) {
                        p.overdues.put(id, overdue);
                    }
                }
                if ("startEvent".equals(ln) && p.startId == null) {
                    p.startId = id;
                }
            }

            for (Element e : flowElems) {
                String src = e.getAttribute("sourceRef");
                String tgt = e.getAttribute("targetRef");
                if (src == null || tgt == null || src.isEmpty() || tgt.isEmpty()) {
                    continue;
                }
                String cond = null;
                NodeList kids = e.getChildNodes();
                for (int k = 0; k < kids.getLength(); k++) {
                    Node c = kids.item(k);
                    if (c instanceof Element && "conditionExpression".equals(localName((Element) c))) {
                        cond = c.getTextContent();
                        break;
                    }
                }
                p.outgoing.computeIfAbsent(src, k -> new ArrayList<>())
                        .add(new Flow(e.getAttribute("id"), tgt, cond));
                p.incomingCount.merge(tgt, 1, Integer::sum);
            }
            return p;
        } catch (Exception e) {
            throw new IllegalStateException("BPMN 解析失败: " + e.getMessage(), e);
        }
    }

    private static AssigneeRule readAssignee(Element task) {
        NodeList kids = task.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Node kid = kids.item(i);
            if (!(kid instanceof Element) || !"extensionElements".equals(localName((Element) kid))) {
                continue;
            }
            NodeList values = kid.getChildNodes();
            for (int k = 0; k < values.getLength(); k++) {
                Node value = values.item(k);
                if (!(value instanceof Element) || !"assignee".equals(localName((Element) value))) {
                    continue;
                }
                Element a = (Element) value;
                return new AssigneeRule(a.getAttribute("type"), a.getAttribute("value"));
            }
        }
        return null;
    }

    private static CountersignRule readCountersign(Element task) {
        NodeList kids = task.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Node kid = kids.item(i);
            if (!(kid instanceof Element) || !"extensionElements".equals(localName((Element) kid))) {
                continue;
            }
            NodeList values = kid.getChildNodes();
            for (int k = 0; k < values.getLength(); k++) {
                Node value = values.item(k);
                if (!(value instanceof Element) || !"countersign".equals(localName((Element) value))) {
                    continue;
                }
                Element cs = (Element) value;
                return new CountersignRule(cs.getAttribute("mode"), cs.getAttribute("ratio"),
                        cs.getAttribute("type"), cs.getAttribute("value"));
            }
        }
        return null;
    }

    private static Map<String, String> readVariables(Element task) {
        Map<String, String> out = new LinkedHashMap<>();
        NodeList kids = task.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Node kid = kids.item(i);
            if (!(kid instanceof Element) || !"extensionElements".equals(localName((Element) kid))) {
                continue;
            }
            NodeList groups = kid.getChildNodes();
            for (int g = 0; g < groups.getLength(); g++) {
                Node group = groups.item(g);
                if (!(group instanceof Element) || !"variables".equals(localName((Element) group))) {
                    continue;
                }
                NodeList items = group.getChildNodes();
                for (int v = 0; v < items.getLength(); v++) {
                    Node item = items.item(v);
                    if (!(item instanceof Element) || !"variable".equals(localName((Element) item))) {
                        continue;
                    }
                    Element var = (Element) item;
                    String name = var.getAttribute("name");
                    if (name != null && !name.isBlank()) {
                        out.put(name.trim(), var.getAttribute("value"));
                    }
                }
            }
        }
        return out;
    }

    private static OverdueRule readOverdue(Element task) {
        NodeList kids = task.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Node kid = kids.item(i);
            if (!(kid instanceof Element) || !"extensionElements".equals(localName((Element) kid))) {
                continue;
            }
            NodeList values = kid.getChildNodes();
            for (int k = 0; k < values.getLength(); k++) {
                Node value = values.item(k);
                if (!(value instanceof Element) || !"overdue".equals(localName((Element) value))) {
                    continue;
                }
                Element overdue = (Element) value;
                int days;
                try {
                    days = Integer.parseInt(overdue.getAttribute("days").trim());
                } catch (NumberFormatException e) {
                    return null;
                }
                return days > 0 ? new OverdueRule(days, overdue.getAttribute("users")) : null;
            }
        }
        return null;
    }

    private static boolean isFlowNode(String ln) {
        return "startEvent".equals(ln) || "userTask".equals(ln) || "exclusiveGateway".equals(ln)
                || "inclusiveGateway".equals(ln) || "parallelGateway".equals(ln) || "endEvent".equals(ln);
    }

    public static String localName(Element e) {
        String name = e.getNodeName();
        int i = name.indexOf(':');
        return i >= 0 ? name.substring(i + 1) : name;
    }

    private static boolean isDirectChildOfProcess(Element e) {
        Node parent = e.getParentNode();
        return parent instanceof Element && "process".equals(localName((Element) parent));
    }

    private static Element firstByLocalName(Document doc, String localName) {
        NodeList l = doc.getElementsByTagName("*");
        for (int i = 0; i < l.getLength(); i++) {
            Node n = l.item(i);
            if (n instanceof Element && localName.equals(localName((Element) n))) {
                return (Element) n;
            }
        }
        return null;
    }

    private static final Pattern SIMPLE = Pattern.compile(
            "^([A-Za-z_]\\w*)\\s*(==|!=)\\s*(?:'([^']*)'|\"([^\"]*)\"|(-?\\d+(?:\\.\\d+)?))$");

    public static boolean conditionTrue(String expr, Map<String, Object> vars) {
        if (expr == null || expr.isBlank()) {
            return true;
        }
        String e = expr.trim();
        if (e.startsWith("${") && e.endsWith("}")) {
            e = e.substring(2, e.length() - 1).trim();
        }
        Matcher m = SIMPLE.matcher(e);
        if (!m.matches()) {
            return false;
        }
        String name = m.group(1);
        String op = m.group(2);
        String lit = m.group(3) != null ? m.group(3) : (m.group(4) != null ? m.group(4) : m.group(5));
        Object actual = vars.get(name);
        boolean eq = Objects.equals(actual == null ? null : String.valueOf(actual), lit);
        return "==".equals(op) ? eq : !eq;
    }
}
