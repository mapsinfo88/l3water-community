package com.l3water.mobile.report;

import java.util.ArrayList;
import java.util.List;

public final class ReportPolicy {

    private ReportPolicy() {
    }

    private record Rule(ReportType type, List<String> keywords) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule(ReportType.INSPECT, List.of("稽查", "督查", "jichaban")),
            new Rule(ReportType.LEAK, List.of(
                    "测漏", "探漏", "检漏", "漏控",
                    "技术班", "测漏组", "侧漏组", "jishuban", "celouzu")),
            new Rule(ReportType.MAINTAIN, List.of(
                    "养护", "维护", "设施",
                    "闸门班", "闸阀班", "养护组", "zhamenban")));

    private static final List<ReportType> ALL = List.of(ReportType.values());

    private static final List<String> NO_REPORT_KEYWORDS = List.of("抢修", "qiangxiuban");

    public static List<ReportType> allowedFor(String postName, String deptName, List<String> roles) {
        String text = (postName == null ? "" : postName) + " "
                + (deptName == null ? "" : deptName) + " "
                + (roles == null ? "" : String.join(" ", roles));
        for (String keyword : NO_REPORT_KEYWORDS) {
            if (text.contains(keyword)) {
                return List.of();
            }
        }
        List<ReportType> hits = new ArrayList<>();
        for (Rule rule : RULES) {
            for (String keyword : rule.keywords()) {
                if (text.contains(keyword)) {
                    hits.add(rule.type());
                    break;
                }
            }
        }
        if (hits.isEmpty()) {
            return ALL;
        }
        List<ReportType> ordered = new ArrayList<>();
        for (ReportType type : ALL) {
            if (hits.contains(type)) {
                ordered.add(type);
            }
        }
        return ordered;
    }

    public static String rejectMessage(String postName, List<ReportType> allowed) {
        String who = (postName == null || postName.isBlank()) ? "当前岗位" : postName;
        if (allowed == null || allowed.isEmpty()) {
            return "当前岗位（" + who + "）未开放现场事件上报，请通过「我的任务」处理对应工单";
        }
        StringBuilder names = new StringBuilder();
        for (ReportType type : allowed) {
            if (names.length() > 0) {
                names.append("、");
            }
            names.append(type.label());
        }
        return "当前岗位（" + who + "）只能上报" + names + "，本类事件请由对应岗位人员上报";
    }
}
