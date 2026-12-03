package com.l3water.domain.work;

import com.l3water.domain.geo.GeoPoint;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record WorkOrder(
        String id,
        String code,
        TaskType type,
        TaskState state,
        String address,
        GeoPoint location,
        String description,
        String eventLevel,
        Instant sentAt,
        Instant limitAt,
        Boolean cutWater,
        Instant expectEndAt,
        Instant finishedAt,
        String senderId,
        String senderName,
        String operatorId,
        String operatorName,
        String eventId,
        String planId,
        String batchNum,
        Map<String, String> formValues) {

    public WorkOrder {
        formValues = formValues == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(formValues));
    }

    public boolean pendingSync() {
        return batchNum != null && !batchNum.isBlank();
    }

    public boolean isOverdue(Instant now) {
        if (limitAt == null || now == null) {
            return false;
        }
        if (state != null && state.isDone()) {
            return false;
        }
        return limitAt.isBefore(now);
    }

    public boolean isPlanTask() {
        return type != null && type.isPlan();
    }
}
