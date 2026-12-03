package com.l3water.dispatch.work;

import java.util.List;

public interface WorkCompensationPort {

    record Pending(String id, WorkDomain domain, String workId, String column, String value,
                   String payload, int retryCount) {
    }

    String FORM_MARKER = "form";

    void record(String operationId, WorkDomain domain, String workId, String operation,
                String column, String value, String flowTaskId, String procInstId,
                String reason, String operator);

    void recordForm(String operationId, WorkDomain domain, String workId, String operation,
                    String payloadJson, String procInstId, String reason, String operator);

    List<Pending> pending(int limit);

    void markDone(String id);

    void markRetryFailed(String id, String error);
}
