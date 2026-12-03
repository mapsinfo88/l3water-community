package com.l3water.bpmadapter.engine;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public final class BpmXmlGuard {

    public static final int MAX_XML_BYTES = 5 * 1024 * 1024;

    private BpmXmlGuard() {
    }

    public static BpmnProcess check(String xml, String actDefId, String versionId) {
        if (xml == null || xml.isBlank()) {
            throw new IllegalArgumentException("xml 不能为空");
        }
        int bytes = xml.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > MAX_XML_BYTES) {
            throw new IllegalArgumentException("BPMN 原文超过 5MB 上限，实际 " + bytes + " 字节");
        }
        BpmnProcess parsed;
        try {
            parsed = BpmnProcess.parse(xml, actDefId, versionId);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("BPMN 解析失败，已拒绝落库：" + e.getMessage());
        }
        if (parsed.startId() == null) {
            throw new IllegalArgumentException("BPMN 缺少 startEvent，引擎无法启动该流程，已拒绝落库");
        }
        List<Map<String, String>> unsupported = BpmnCapabilities.unsupported(xml);
        if (!unsupported.isEmpty()) {
            throw new IllegalArgumentException("BPMN 含引擎不支持的节点，已拒绝落库：" + describe(unsupported)
                    + "。当前引擎仅支持 " + String.join(" / ", BpmnCapabilities.SUPPORTED_NODES)
                    + "（详见 GET /vdms/bpm/design/capabilities）");
        }

        for (Map.Entry<String, BpmnProcess.CountersignRule> e : parsed.countersigns().entrySet()) {
            String nodeId = e.getKey();
            String problem = e.getValue().problem();
            if (problem != null) {
                throw new IllegalArgumentException("节点 " + nodeId + "（" + parsed.nameOf(nodeId)
                        + "）的会签配置有误：" + problem);
            }
            BpmnProcess.AssigneeRule assignee = parsed.assigneeOf(nodeId);
            if (assignee != null && "group".equals(assignee.type)) {
                throw new IllegalArgumentException("节点 " + nodeId + "（" + parsed.nameOf(nodeId)
                        + "）同时配了候选组办理人和会签：会签要求应签人确定，请删掉 group 办理人");
            }
        }
        return parsed;
    }

    public static int byteLength(String xml) {
        return xml == null ? 0 : xml.getBytes(StandardCharsets.UTF_8).length;
    }

    public static String describe(List<Map<String, String>> issues) {
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(issues.size(), 5);
        for (int i = 0; i < limit; i++) {
            Map<String, String> m = issues.get(i);
            if (i > 0) {
                sb.append("；");
            }
            sb.append(m.get("type")).append("(id=").append(m.get("id"));
            String name = m.get("name");
            if (name != null && !name.isEmpty()) {
                sb.append(",name=").append(name);
            }
            sb.append(')');
        }
        if (issues.size() > limit) {
            sb.append(" 等共 ").append(issues.size()).append(" 个");
        }
        return sb.toString();
    }
}
