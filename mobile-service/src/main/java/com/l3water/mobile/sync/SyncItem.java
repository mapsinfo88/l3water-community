package com.l3water.mobile.sync;

import java.util.Map;

public record SyncItem(
        String taskType,
        String taskId,
        String action,
        Map<String, Object> payload,
        Long clientTime
) {
}
