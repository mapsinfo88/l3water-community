package com.l3water.bpmadapter.engine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class BpmDiagramSupport {

    private static final String DI_NS = "http://www.omg.org/spec/BPMN/20100524/DI";
    private static final String DC_NS = "http://www.omg.org/spec/DD/20100524/DC";
    private static final String DD_NS = "http://www.omg.org/spec/DD/20100524/DI";

    private static final Pattern DIAGRAM_RE =
            Pattern.compile("<(\\w+:)?BPMNDiagram[\\s>]");

    private static final Pattern NODE_RE = Pattern.compile(
            "<(\\w+:)?(startEvent|endEvent|userTask|serviceTask|scriptTask|manualTask|"
                    + "businessRuleTask|sendTask|receiveTask|exclusiveGateway|inclusiveGateway|"
                    + "parallelGateway|eventBasedGateway|complexGateway|subProcess|callActivity|"
                    + "intermediateCatchEvent|intermediateThrowEvent|boundaryEvent)"
                    + "\\b[^>]*?\\bid\\s*=\\s*\"([^\"]+)\"[^>]*>",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern FLOW_RE = Pattern.compile(
            "<(\\w+:)?sequenceFlow\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern FLOW_SRC_RE =
            Pattern.compile("\\bsourceRef\\s*=\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern FLOW_DST_RE =
            Pattern.compile("\\btargetRef\\s*=\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern ID_ATTR_RE =
            Pattern.compile("\\bid\\s*=\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);

    private static final Pattern TYPE_ATTR_RE =
            Pattern.compile("\\btype\\s*=\\s*\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);

    private BpmDiagramSupport() {
    }

    public static boolean hasDiagram(String xml) {
        if (xml == null || xml.isBlank()) {
            return false;
        }
        return DIAGRAM_RE.matcher(xml).find();
    }

    public static String ensureDiagram(String xml) {
        if (xml == null || xml.isBlank() || hasDiagram(xml)) {
            return xml;
        }
        String diagram = buildDiagram(xml);
        if (diagram == null) {
            return xml;
        }
        int close = xml.lastIndexOf("</");
        if (close < 0) {
            return xml;
        }
        return xml.substring(0, close) + diagram + xml.substring(close);
    }

    private static String buildDiagram(String xml) {
        Map<String, String> nodeTypes = new LinkedHashMap<>();
        Matcher nm = NODE_RE.matcher(xml);
        while (nm.find()) {
            nodeTypes.put(nm.group(3), nm.group(2));
        }
        if (nodeTypes.isEmpty()) {
            return null;
        }

        List<String[]> flows = new ArrayList<>();
        Matcher fm = FLOW_RE.matcher(xml);
        while (fm.find()) {
            String tag = fm.group(0);
            Matcher id = ID_ATTR_RE.matcher(tag);
            Matcher src = FLOW_SRC_RE.matcher(tag);
            Matcher dst = FLOW_DST_RE.matcher(tag);
            if (id.find() && src.find() && dst.find()) {
                flows.add(new String[] { id.group(1), src.group(1), dst.group(1) });
            }
        }

        List<String> order = layoutOrder(nodeTypes, flows);

        Map<String, double[]> bounds = new LinkedHashMap<>();
        int col = 0;
        for (String id : order) {
            String type = nodeTypes.getOrDefault(id, "userTask");
            double[] size = shapeSize(type);
            double x = 160 + col * 180.0;
            double y = 160;
            bounds.put(id, new double[] { x, y, size[0], size[1] });
            col++;
        }

        int extra = 0;
        for (String id : nodeTypes.keySet()) {
            if (!bounds.containsKey(id)) {
                double[] size = shapeSize(nodeTypes.getOrDefault(id, "userTask"));
                bounds.put(id, new double[] { 160 + extra * 180.0, 320, size[0], size[1] });
                extra++;
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("  <bpmndi:BPMNDiagram id=\"BPMNDiagram_l3_auto\">\n");

        sb.append("    <bpmndi:BPMNPlane id=\"BPMNPlane_l3_auto\" bpmnElement=\"")
                .append(processIdOf(xml)).append("\">\n");
        for (Map.Entry<String, double[]> entry : bounds.entrySet()) {
            String id = entry.getKey();
            double[] b = entry.getValue();
            sb.append("      <bpmndi:BPMNShape id=\"BPMNShape_").append(id).append("\"")
                    .append(" bpmnElement=\"").append(id).append("\">\n");
            sb.append("        <omgdc:Bounds x=\"").append(fmt(b[0])).append("\" y=\"").append(fmt(b[1]))
                    .append("\" width=\"").append(fmt(b[2])).append("\" height=\"").append(fmt(b[3]))
                    .append("\"/>\n");
            sb.append("      </bpmndi:BPMNShape>\n");
        }
        for (String[] flow : flows) {
            double[] s = bounds.get(flow[1]);
            double[] t = bounds.get(flow[2]);
            if (s == null || t == null) {
                continue;
            }
            double sx = s[0] + s[2] / 2;
            double sy = s[1] + s[3] / 2;
            double tx = t[0] + t[2] / 2;
            double ty = t[1] + t[3] / 2;
            sb.append("      <bpmndi:BPMNEdge id=\"BPMNEdge_").append(flow[0]).append("\"")
                    .append(" bpmnElement=\"").append(flow[0]).append("\">\n");
            sb.append("        <omgdi:waypoint x=\"").append(fmt(sx)).append("\" y=\"").append(fmt(sy))
                    .append("\"/>\n");
            sb.append("        <omgdi:waypoint x=\"").append(fmt(tx)).append("\" y=\"").append(fmt(ty))
                    .append("\"/>\n");
            sb.append("      </bpmndi:BPMNEdge>\n");
        }
        sb.append("    </bpmndi:BPMNPlane>\n");
        sb.append("  </bpmndi:BPMNDiagram>\n");
        return sb.toString();
    }

    private static String processIdOf(String xml) {
        Matcher m = Pattern.compile("<(\\w+:)?process\\b[^>]*>").matcher(xml);
        if (m.find()) {
            Matcher id = ID_ATTR_RE.matcher(m.group(0));
            if (id.find()) {
                return id.group(1);
            }
        }
        return "process";
    }

    private static List<String> layoutOrder(Map<String, String> nodeTypes, List<String[]> flows) {
        List<String> order = new ArrayList<>();
        List<String> starts = new ArrayList<>();
        for (Map.Entry<String, String> e : nodeTypes.entrySet()) {
            if ("startEvent".equalsIgnoreCase(e.getValue())) {
                starts.add(e.getKey());
            }
        }
        if (starts.isEmpty()) {

            order.addAll(nodeTypes.keySet());
            return order;
        }
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        java.util.Deque<String> queue = new java.util.ArrayDeque<>();
        for (String start : starts) {
            queue.add(start);
        }
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (!seen.add(current)) {
                continue;
            }
            order.add(current);
            for (String[] flow : flows) {
                if (flow[1].equals(current)) {
                    queue.add(flow[2]);
                }
            }
        }
        return order;
    }

    private static double[] shapeSize(String type) {
        String t = type.toLowerCase();
        if (t.contains("event")) {
            return new double[] { 36, 36 };
        }
        if (t.contains("gateway")) {
            return new double[] { 50, 50 };
        }
        return new double[] { 100, 80 };
    }

    private static String fmt(double v) {
        if (v == Math.rint(v)) {
            return String.valueOf((long) v);
        }
        return String.valueOf(Math.round(v * 100) / 100.0);
    }

    public static String ensureNamespaces(String xml) {
        if (xml == null || xml.isBlank() || xml.contains("xmlns:bpmndi=")) {
            return xml;
        }

        Matcher m = Pattern.compile("<(\\w+:)?definitions\\b").matcher(xml);
        if (!m.find()) {
            return xml;
        }
        int tagEnd = xml.indexOf('>', m.start());
        if (tagEnd < 0) {
            return xml;
        }

        String ns = " xmlns:bpmndi=\"" + DI_NS + "\""
                + " xmlns:omgdc=\"" + DC_NS + "\""
                + " xmlns:omgdi=\"" + DD_NS + "\"";
        return xml.substring(0, tagEnd) + ns + xml.substring(tagEnd);
    }
}
