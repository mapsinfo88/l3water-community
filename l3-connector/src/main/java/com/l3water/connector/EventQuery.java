package com.l3water.connector;

import com.l3water.domain.event.EventRegState;

public record EventQuery(String keyword, EventRegState regState, String sourceId, int offset, int limit) {

    public static EventQuery of(String keyword, Integer isReg, String sourceId, int offset, int limit) {
        EventRegState state;
        if (isReg == null) {
            state = null;
        } else {
            state = EventRegState.of(isReg);
            if (state == null) {
                throw new IllegalArgumentException("未知的 regState 码值: " + isReg);
            }
        }
        return new EventQuery(keyword, state, sourceId, offset, limit);
    }
}
