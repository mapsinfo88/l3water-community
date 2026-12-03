package com.l3water.bpmadapter.web;

public record RuntimeTaskView(
        String taskId,
        String taskName,
        String taskDefKey,
        String assignee
) {
}
