package com.l3water.domain.event;

import com.l3water.domain.geo.GeoPoint;

import java.time.Instant;

public record Event(
        String id,
        String sourceId,
        String description,
        String address,
        String eventLevel,
        GeoPoint location,
        Instant reportedAt,
        Instant registeredAt,
        EventRegState regState,
        String reporter,
        String reporterId,
        String reporterPhone,
        String batchNum,
        String image,
        String video,
        String reason,
        Integer limitTime,
        Instant sentAt,
        String processId) {

    public boolean isWaitReg() {
        return regState == EventRegState.WAIT_REG;
    }

    public boolean isAccepted() {
        return regState == EventRegState.REGISTERED || regState == EventRegState.DISPATCHED;
    }

    public boolean hasPlausibleLocation() {
        return location != null && location.isPlausible();
    }
}
