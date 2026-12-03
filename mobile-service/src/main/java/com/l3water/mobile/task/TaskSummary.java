package com.l3water.mobile.task;

public record TaskSummary(
        String taskType,
        String taskTypeName,
        String taskId,
        String code,
        String addr,
        Double lon,
        Double lat,
        String eventLevel,
        String taskState,
        String taskStateName,
        String sendTime,
        String sender,
        String senderName,
        String operator,
        String operatorName,
        String limitTime,

        Integer isCutWater,

        String expectEndTime,
        String finishTime,
        String description,
        String eventId,
        String batchNum,
        String planId,

        String planBeginTime,
        String planEndTime,

        String taskStartTime,

        String stopReason,

        String valveInfo,

        String planCutWaterTime,

        String maintainMonth,

        Integer limitHours,

        String planTarget,
        Long version
) {
}
