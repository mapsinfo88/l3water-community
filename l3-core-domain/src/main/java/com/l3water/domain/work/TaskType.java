package com.l3water.domain.work;

public enum TaskType {

    LEAK("0", "测漏工单", false),

    REPAIR("1", "抢修", false),

    WATER_SUPPLY("2", "停水", false),

    EQUIP("3", "设施维护", false),

    LOCATION("4", "漏点定位", false),

    ILLEGAL_USE("6", "违章跑水", false),

    LEAK_PLAN("7", "测漏任务单", true),

    EQUIP_PLAN("8", "设施维护计划", true),

    INSPECT_PLAN("9", "巡检工单", true),

    UNKNOWN("?", "未知", false);

    private final String code;
    private final String label;
    private final boolean plan;

    TaskType(String code, String label, boolean plan) {
        this.code = code;
        this.label = label;
        this.plan = plan;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    public boolean isPlan() {
        return plan;
    }

    public boolean supportsAccept() {
        return !plan && this != UNKNOWN;
    }

    public boolean supportsFinish() {
        return plan || this != UNKNOWN;
    }

    public static TaskType of(String code) {
        if (code == null) {
            return null;
        }
        for (TaskType t : values()) {
            if (t.code.equals(code)) {
                return t;
            }
        }
        return null;
    }
}
