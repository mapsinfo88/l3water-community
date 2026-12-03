package com.l3water.mobile.task;

import java.util.List;

public enum TaskScope {

    TODO(List.of("0", "1", "2", "3")),

    DOING(List.of("2", "3")),

    DONE(List.of("4", "5", "-4", "-1")),

    ALL(null);

    private final List<String> states;

    TaskScope(List<String> states) {
        this.states = states;
    }

    public List<String> states() {
        return states;
    }

    public static TaskScope of(String raw) {
        if (raw == null || raw.isBlank()) {
            return TODO;
        }
        for (TaskScope s : values()) {
            if (s.name().equalsIgnoreCase(raw.trim())) {
                return s;
            }
        }
        throw new IllegalArgumentException("scope 取值非法：" + raw + "（可选 todo/doing/done/all）");
    }
}
