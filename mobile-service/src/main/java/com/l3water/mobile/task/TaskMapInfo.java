package com.l3water.mobile.task;

public record TaskMapInfo(
        String taskType,
        String taskId,
        String code,
        String planId,
        String operator,
        String execState,
        String arrangeTime,
        String taskStartTime,
        String taskEndTime,
        String planBeginTime,
        String planEndTime,
        String addr,
        Double lon,
        Double lat,
        String routingArea,
        String routingLine,
        int signedCount,
        int totalCount,
        String mapScope
) {
}
