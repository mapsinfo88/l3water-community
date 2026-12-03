package com.l3water.domain.event;

public enum EventRegState {

    WAIT_REG(0, "待立案"),

    REGISTERED(1, "已立案"),

    DISPATCHED(2, "已派单"),

    REJECTED(-1, "不予立案");

    private final int code;
    private final String label;

    EventRegState(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public int code() {
        return code;
    }

    public String label() {
        return label;
    }

    public static EventRegState of(Integer code) {
        if (code == null) {
            return null;
        }
        for (EventRegState s : values()) {
            if (s.code == code) {
                return s;
            }
        }
        return null;
    }
}
