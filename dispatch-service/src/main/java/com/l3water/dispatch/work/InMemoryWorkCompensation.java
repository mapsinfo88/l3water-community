package com.l3water.dispatch.work;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@Profile("test")
public class InMemoryWorkCompensation implements WorkCompensationPort {

    public final List<String[]> records = new ArrayList<>();

    public final List<String> done = new ArrayList<>();

    private int seq = 0;

    @Override
    public void record(String operationId, WorkDomain domain, String workId, String operation,
                       String column, String value, String flowTaskId, String procInstId,
                       String reason, String operator) {
        add(domain, workId, operation, column, value, null, reason);
    }

    @Override
    public void recordForm(String operationId, WorkDomain domain, String workId, String operation,
                           String payloadJson, String procInstId, String reason, String operator) {
        add(domain, workId, operation, FORM_MARKER, null, payloadJson, reason);
    }

    private void add(WorkDomain domain, String workId, String operation, String column,
                     String value, String payload, String reason) {
        for (String[] r : records) {

            if (r[0].equals(domain.name()) && r[1].equals(workId)
                    && r[2].equals(operation) && r[3].equals(column)) {
                return;
            }
        }
        records.add(new String[] {domain.name(), workId, operation, column, value, reason, payload});
    }

    @Override
    public List<Pending> pending(int limit) {
        List<Pending> out = new ArrayList<>();
        for (String[] r : records) {
            WorkDomain domain = WorkDomain.valueOf(r[0]);
            out.add(new Pending("mem-" + (seq++), domain, r[1], r[3], r[4], r[6], 0));
            if (out.size() >= limit) {
                break;
            }
        }
        return out;
    }

    @Override
    public void markDone(String id) {
        done.add(id);
    }

    @Override
    public void markRetryFailed(String id, String error) {

    }
}
