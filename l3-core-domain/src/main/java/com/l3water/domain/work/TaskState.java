package com.l3water.domain.work;

public enum TaskState {

    UNASSIGNED("0", "未分配"),

    NOT_STARTED("1", "未执行"),

    ACCEPTED("2", "已接单"),

    EXECUTING("3", "已执行"),

    FINISHED("4", "已完成"),

    CONFIRMED("5", "已确认"),

    INCOMPLETE("-4", "未完成"),

    REJECTED("-1", "已拒单");

    private final String code;
    private final String label;

    TaskState(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    public boolean isDone() {
        return this == FINISHED || this == CONFIRMED || this == INCOMPLETE || this == REJECTED;
    }

    public boolean isDoing() {
        return this == ACCEPTED || this == EXECUTING;
    }

    public static TaskState of(String code) {
        if (code == null) {
            return null;
        }
        for (TaskState s : values()) {
            if (s.code.equals(code)) {
                return s;
            }
        }
        return null;
    }
}
