package com.l3water.dispatch.work;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Conditional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.l3water.dispatch.config.DispatchDbUrlPresentCondition;

@Component
@Conditional(DispatchDbUrlPresentCondition.class)
public class JdbcWorkCompensation implements WorkCompensationPort {

    private final JdbcTemplate jdbc;

    public JdbcWorkCompensation(@Qualifier("dispatchJdbcTemplate") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void record(String operationId, WorkDomain domain, String workId, String operation,
                       String column, String value, String flowTaskId, String procInstId,
                       String reason, String operator) {
        try {
            jdbc.update("insert into work_flow_compensation"
                            + " (ID, OPERATION_ID, DOMAIN, WORK_ID, OPERATION, SET_COLUMN, SET_VALUE,"
                            + "  FLOW_TASK_ID, PROC_INST_ID, STATUS, REASON, RETRY_COUNT, OPERATOR, CREATE_TIME)"
                            + " values (?,?,?,?,?,?,?,?,?,'pending',?,0,?,?)",
                    UUID.randomUUID().toString().replace("-", "").substring(0, 32),
                    operationId, domain.name(), workId, operation, column, value,
                    flowTaskId, procInstId, truncate(reason, 512), operator,
                    new Timestamp(new Date().getTime()));
        } catch (DuplicateKeyException e) {

        }
    }

    @Override
    public void recordForm(String operationId, WorkDomain domain, String workId, String operation,
                           String payloadJson, String procInstId, String reason, String operator) {
        try {
            jdbc.update("insert into work_flow_compensation"
                            + " (ID, OPERATION_ID, DOMAIN, WORK_ID, OPERATION, SET_COLUMN, SET_VALUE,"
                            + "  PAYLOAD, FLOW_TASK_ID, PROC_INST_ID, STATUS, REASON, RETRY_COUNT,"
                            + "  OPERATOR, CREATE_TIME)"
                            + " values (?,?,?,?,?,?,NULL,?,NULL,?,'pending',?,0,?,?)",
                    UUID.randomUUID().toString().replace("-", "").substring(0, 32),
                    operationId, domain.name(), workId, operation, FORM_MARKER,
                    payloadJson, procInstId, truncate(reason, 512), operator,
                    new Timestamp(new Date().getTime()));
        } catch (DuplicateKeyException e) {

        }
    }

    @Override
    public List<Pending> pending(int limit) {
        StringBuilder sql = new StringBuilder(
                "select ID, DOMAIN, WORK_ID, SET_COLUMN, SET_VALUE, PAYLOAD, RETRY_COUNT"
                        + " from work_flow_compensation where STATUS='pending'"
                        + " order by CREATE_TIME asc limit ?");
        List<Pending> out = new ArrayList<>();
        for (var row : jdbc.queryForList(sql.toString(), Math.max(1, limit))) {
            String domainName = String.valueOf(row.get("DOMAIN"));
            WorkDomain domain = null;
            for (WorkDomain d : WorkDomain.values()) {
                if (d.name().equals(domainName)) {
                    domain = d;
                    break;
                }
            }
            if (domain == null) {
                continue;
            }
            out.add(new Pending(
                    String.valueOf(row.get("ID")),
                    domain,
                    String.valueOf(row.get("WORK_ID")),
                    String.valueOf(row.get("SET_COLUMN")),
                    row.get("SET_VALUE") == null ? null : String.valueOf(row.get("SET_VALUE")),
                    row.get("PAYLOAD") == null ? null : String.valueOf(row.get("PAYLOAD")),
                    ((Number) row.get("RETRY_COUNT")).intValue()));
        }
        return out;
    }

    @Override
    public void markDone(String id) {
        jdbc.update("update work_flow_compensation set STATUS='done', UPDATE_TIME=? where ID=?",
                new Timestamp(new Date().getTime()), id);
    }

    @Override
    public void markRetryFailed(String id, String error) {
        jdbc.update("update work_flow_compensation set RETRY_COUNT=RETRY_COUNT+1,"
                        + " LAST_ERROR=?, UPDATE_TIME=? where ID=?",
                truncate(error, 512), new Timestamp(new Date().getTime()), id);
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
