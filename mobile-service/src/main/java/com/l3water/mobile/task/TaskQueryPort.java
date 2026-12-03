package com.l3water.mobile.task;

import java.util.List;

public interface TaskQueryPort {

    PageResult<TaskSummary> query(TaskQuery query);

    boolean available();

    TaskMapInfo mapInfo(String taskId);

    record TaskQuery(
            String userId,
            TaskScope scope,
            List<String> taskTypes,
            Long since,
            Long sendFrom,
            Long sendTo,
            Long finishFrom,
            Long finishTo,
            String keyword,
            int page,
            int size,
            String sort
    ) {
    }

    record PageResult<T>(long total, int page, int size, List<T> list) {
    }
}
