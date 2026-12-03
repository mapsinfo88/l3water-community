package com.l3water.security.authz;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AuthzRules {

    private AuthzRules() {}

    public static final String SKIP = "SKIP";

    public static final Map<String, Set<String>> UNIT_TOP_NAMES = unitNames();

    public static final Map<String, String> PREFIX_TO_UNIT = prefixRules();

    public static final Set<String> READ_POST_PATHS = Collections.unmodifiableSet(
            new LinkedHashSet<>(Arrays.asList(
                    "/bpm/task/exists",
                    "/bpm/task/existsBatch",
                    "/equip/getBatchJudgmentWorkFlowTaskId.mvc",
                    "/equip/getEquipManGroupMemberByGroupId.mvc",
                    "/equip/getJudgmentWorkFlowTaskId.mvc",
                    "/equip/getUserListByDeptId.mvc",
                    "/event/listPage",
                    "/gis/query/byAttribute",
                    "/gis/stats/pipes",
                    "/leak/getBatchJudgmentWorkFlowTaskId.mvc",
                    "/leak/getJudgmentWorkFlowTaskId.mvc",
                    "/leak/getLeakManGroupMemberByGroupId.mvc",
                    "/leak/getUserListByDeptId.mvc",
                    "/mapping/preview",
                    "/mapping/validate",
                    "/routing/getBatchJudgmentWorkFlowTaskId.mvc",
                    "/routing/getJudgmentWorkFlowTaskId.mvc",
                    "/routing/getMobileTasks_xj.mvc",
                    "/routing/getRoutingHistXy.mvc",
                    "/routing/getRoutingManGroupMemberByGroupId.mvc",
                    "/routing/getRoutingMans.mvc",
                    "/routing/getRoutingMansXy.mvc",
                    "/routing/getUserListByDeptId.mvc",
                    "/workEquip/detail",
                    "/workEquip/listPage",
                    "/workIllRunWater/detail",
                    "/workIllRunWater/listPage",
                    "/workLeak/detail",
                    "/workLeak/listPage",
                    "/workLocation/detail",
                    "/workLocation/listPage",
                    "/workRepair/detail",
                    "/workRepair/listPage",
                    "/workWaterSupply/detail",
                    "/workWaterSupply/listPage")));

    public static String normalize(String rawPath) {
        if (rawPath == null) {
            return "";
        }
        String p = rawPath.trim();
        if (p.startsWith("//")) {
            p = "/" + p.replaceFirst("^/+", "");
        }
        if (p.startsWith("/vdms/")) {
            p = p.substring(5);
        } else if (p.equals("/vdms")) {
            return "/";
        }
        while (p.contains("//")) {
            p = p.replace("//", "/");
        }
        if (p.length() > 1 && p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p;
    }

    public static boolean isMetaPath(String normalizedPath) {
        if (normalizedPath == null || normalizedPath.isEmpty()) {
            return false;
        }
        int slash = normalizedPath.lastIndexOf('/');
        String last = slash < 0 ? normalizedPath : normalizedPath.substring(slash + 1);
        return last.startsWith("_");
    }

    public static String unitOf(String normalizedPath) {
        String bestPrefix = null;
        String bestUnit = null;
        for (Map.Entry<String, String> e : PREFIX_TO_UNIT.entrySet()) {
            String prefix = e.getKey();
            if (normalizedPath.equals(prefix) || normalizedPath.startsWith(prefix + "/")) {
                if (bestPrefix == null || prefix.length() > bestPrefix.length()) {
                    bestPrefix = prefix;
                    bestUnit = e.getValue();
                }
            }
        }
        return bestUnit;
    }

    public static Set<String> topNamesOf(String unit) {
        Set<String> names = UNIT_TOP_NAMES.get(unit);
        return names == null ? Collections.emptySet() : names;
    }

    public static boolean isReadOnlyMethod(String method) {
        return method == null
                || "GET".equalsIgnoreCase(method)
                || "HEAD".equalsIgnoreCase(method)
                || "OPTIONS".equalsIgnoreCase(method)
                || "TRACE".equalsIgnoreCase(method);
    }

    public static String normalizeName(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("\\s+", "")
                  .replaceAll("[（(].*?[)）]", "")
                  .trim()
                  .toLowerCase(java.util.Locale.ROOT);
    }

    private static Set<String> names(String... arr) {
        Set<String> out = new LinkedHashSet<>();
        for (String s : arr) {
            out.add(normalizeName(s));
        }
        return Collections.unmodifiableSet(out);
    }

    private static Map<String, Set<String>> unitNames() {
        Map<String, Set<String>> m = new LinkedHashMap<>();
        m.put("GIS", names("GIS分析", "GIS 分析", "GIS"));
        m.put("MONITOR", names("在线监测"));
        m.put("DISPATCH", names("调度管理"));
        m.put("ROUTING", names("巡检管理"));
        m.put("LEAK", names("测漏管理"));
        m.put("EQUIP", names("设施维护管理", "设施维护"));
        m.put("KPI", names("绩效分析"));
        m.put("FLOW", names("流程管理"));
        m.put("BUSINESS", names("业务办理"));

        m.put("EVENT_REPORT", names("调度管理", "业务办理"));

        m.put("SYSTEM", names("系统设置", "系统管理", "组织管理"));
        m.put("ALARM", names("报警"));
        m.put(SKIP, names());
        return Collections.unmodifiableMap(m);
    }

    private static Map<String, String> prefixRules() {
        Map<String, String> m = new LinkedHashMap<>();

        m.put("/auth", SKIP);
        m.put("/login", SKIP);
        m.put("/system/profile", SKIP);
        m.put("/mobile", SKIP);

        m.put("/attachment/mobileUpload", SKIP);
        m.put("/attachment/mobileUpload.do", SKIP);
        m.put("/attachment/mobileUpload.mvc", SKIP);

        m.put("/bpm", SKIP);

        m.put("/mapping", SKIP);

        m.put("/bpm/design", "FLOW");
        m.put("/bpm/runtime", "BUSINESS");
        m.put("/alarmSetting", "SYSTEM");
        m.put("/system", "SYSTEM");
        m.put("/question", "GIS");
        m.put("/attachment", "GIS");
        m.put("/gis", "GIS");
        m.put("/devicepara", "MONITOR");
        m.put("/device", "MONITOR");
        m.put("/areaRelate", "MONITOR");
        m.put("/area", "MONITOR");
        m.put("/monnitor", "MONITOR");
        m.put("/bigUser", "MONITOR");
        m.put("/eventWork", "DISPATCH");

        m.put("/event/reportEvent", "EVENT_REPORT");

        for (String d : new String[] {"Leak", "Repair", "WaterSupply", "Equip", "Location", "IllRunWater"}) {
            m.put("/work" + d + "/submit" + d + "Mobile", "EVENT_REPORT");
            m.put("/work" + d + "/finish" + d + "Mobile", "EVENT_REPORT");
            m.put("/work" + d + "/accept" + d + "Task", "EVENT_REPORT");
            m.put("/work" + d + "/refuse" + d + "Task", "EVENT_REPORT");
        }
        m.put("/event", "DISPATCH");
        m.put("/alarmInfo", "DISPATCH");
        m.put("/dispatchReport", "DISPATCH");

        m.put("/workLeak", "DISPATCH");
        m.put("/workEquip", "DISPATCH");
        m.put("/workRepair", "DISPATCH");
        m.put("/workIllRunWater", "DISPATCH");
        m.put("/workLocation", "DISPATCH");
        m.put("/workWaterSupply", "DISPATCH");
        m.put("/leak", "LEAK");
        m.put("/equip", "EQUIP");
        m.put("/routing", "ROUTING");
        m.put("/kpi", "KPI");
        m.put("/alarm", "ALARM");
        return Collections.unmodifiableMap(m);
    }

    public static List<String> unitsInTable() {
        return new java.util.ArrayList<>(UNIT_TOP_NAMES.keySet());
    }
}
