package com.l3water.dispatch.workquery;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.l3water.dispatch.work.WorkDomain;

public interface WorkQueryPort {

    Set<String> VALID_STATUSES = Set.of("1", "2", "3", "4", "5", "-1");

    record Filters(Set<String> taskStatuses, String startTime, String endTime, String keyword,
                   Set<String> operators) {

        public Filters(Set<String> taskStatuses, String startTime, String endTime, String keyword) {
            this(taskStatuses, startTime, endTime, keyword, null);
        }
    }

    record Page(List<Map<String, Object>> dataList, int pageNo, int pageSize, long total, int pages) {
    }

    Page list(WorkDomain d, Filters f, int pageNo, int pageSize);

    Map<String, Object> detail(WorkDomain d, String id);
}
