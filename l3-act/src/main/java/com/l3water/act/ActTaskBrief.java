package com.l3water.act;

public record ActTaskBrief(
        String taskId,
        String taskName,
        String taskDefKey,
        String assignee
) {
}
