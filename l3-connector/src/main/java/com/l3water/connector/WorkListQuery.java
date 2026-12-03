package com.l3water.connector;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record WorkListQuery(
        Set<String> taskStatuses,
        String startTime,
        String endTime,
        String keyword,
        Set<String> operators,
        int pageNo,
        int pageSize) {

    public static final Set<String> VALID_STATUSES = Set.of("1", "2", "3", "4", "5", "-1");

    public WorkListQuery {
        taskStatuses = normalize(taskStatuses);
        operators = operators == null ? Set.of() : new LinkedHashSet<>(operators);
    }

    private static Set<String> normalize(Set<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return Set.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String s : raw) {
            if (s == null) {
                continue;
            }
            String v = s.trim();
            if (VALID_STATUSES.contains(v)) {
                out.add(v);
            }
        }
        return out;
    }

    public static WorkListQuery of(List<String> taskStatuses, String startTime, String endTime,
                                   String keyword, List<String> operators, int pageNo, int pageSize) {
        return new WorkListQuery(
                taskStatuses == null ? null : new LinkedHashSet<>(taskStatuses),
                startTime, endTime, keyword,
                operators == null ? null : new LinkedHashSet<>(operators),
                pageNo, pageSize);
    }

    public List<String> statusList() {
        return new ArrayList<>(taskStatuses);
    }

    public List<String> operatorList() {
        return new ArrayList<>(operators);
    }
}
