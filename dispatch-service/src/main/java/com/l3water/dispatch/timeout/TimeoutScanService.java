package com.l3water.dispatch.timeout;

import java.net.InetAddress;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.l3water.dispatch.work.WorkDomain;

@Component
public class TimeoutScanService {

    private static final Logger log = LoggerFactory.getLogger(TimeoutScanService.class);

    private static final String LOCK_NAME = "work-timeout-scan";

    private static final int LEASE_SECONDS = 300;

    private static final int BATCH_LIMIT = 200;
    private static final String RULE_KEY = "task-deadline";

    private static final Set<WorkDomain> HAS_DELAY_FLAG =
            Set.of(WorkDomain.LEAK, WorkDomain.EQUIP, WorkDomain.REPAIR);

    private record PlanTask(String table, String pk, String doneColumn, String label) {}

    private static final List<PlanTask> PLAN_TASKS = List.of(
            new PlanTask("leaktask", "Leak_Task_ID", "finish_Time", "测漏计划任务"),
            new PlanTask("equiptask", "Equip_Task_ID", "finish_Time", "设施维护计划任务"),
            new PlanTask("routingtask", "Routing_Task_ID", "task_end_time", "巡检计划任务"));

    private static final String PLAN_DONE_STATUS =
            "'已完成','已确认','已拒单','未完成','4','5','-1','-4'";

    private final JdbcTemplate jdbcZ;

    private final String owner;

    private final com.l3water.dispatch.bpm.BpmClient bpm;

    public TimeoutScanService(
            @Qualifier("dispatchJdbcTemplate") org.springframework.beans.factory.ObjectProvider<JdbcTemplate> provider,
            com.l3water.dispatch.bpm.BpmClient bpm) {
        this.jdbcZ = provider.getIfAvailable();
        this.bpm = bpm;
        this.owner = buildOwner();
        if (this.jdbcZ == null) {
            log.info("任务超时扫描未启用：本服务未装配 sjspipe 数据源（缺 L3_DISPATCH_DB_URL）");
        }
    }

    @Scheduled(fixedDelayString = "${dispatch.timeout.scan-interval-ms:60000}",
               initialDelayString = "${dispatch.timeout.initial-delay-ms:30000}")
    public void scheduledScan() {
        try {
            scanOnce();
        } catch (RuntimeException e) {

            log.warn("任务超时扫描异常：{}", e.toString());
        }
    }

    public int scanOnce() {
        if (jdbcZ == null) {
            return 0;
        }
        if (!acquireLease()) {
            return 0;
        }
        try {
            Map<String, String> cfg = loadConfig();
            int graceMinutes = intOf(cfg.get("dispatch.timeout.grace-minutes"), 0);
            boolean remindEnabled = intOf(cfg.get("dispatch.timeout.remind-enabled"), 1) == 1;
            boolean planLineEnabled = intOf(cfg.get("dispatch.timeout.planline-enabled"), 1) == 1;

            int handled = 0;
            for (WorkDomain d : WorkDomain.values()) {
                handled += scanDomain(d, graceMinutes, remindEnabled);
            }
            if (planLineEnabled) {
                for (PlanTask t : PLAN_TASKS) {
                    handled += scanPlanTask(t, graceMinutes, remindEnabled);
                }
            }
            if (handled > 0) {
                log.info("任务超时扫描：本轮新处理 {} 条（宽限 {} 分钟，催办留痕 {}，计划线 {}）",
                        handled, graceMinutes, remindEnabled ? "开" : "关", planLineEnabled ? "开" : "关");
            }
            return handled;
        } finally {
            releaseLease();
        }
    }

    private int scanPlanTask(PlanTask t, int graceMinutes, boolean remindEnabled) {
        String sql = "select " + t.pk() + " id, Process_ID processId, Deadline deadline"
                + " from " + t.table()
                + " where Deadline is not null and " + t.doneColumn() + " is null"
                + " and (Task_Status is null or Task_Status not in (" + PLAN_DONE_STATUS + "))"
                + " and Deadline < date_sub(now(), interval ? minute)"
                + " order by Deadline asc limit " + BATCH_LIMIT;
        List<Map<String, Object>> rows;
        try {
            rows = jdbcZ.queryForList(sql, graceMinutes);
        } catch (RuntimeException e) {
            log.warn("扫描 {}（{}）失败：{}", t.table(), t.label(), e.toString());
            return 0;
        }
        int handled = 0;
        for (Map<String, Object> row : rows) {
            String id = str(row.get("id"));
            if (id == null) {
                continue;
            }
            if (claim(t.table(), id, (Date) row.get("deadline"))) {
                markDelay(t.table(), t.pk(), id);
                if (remindEnabled) {
                    remind(t.table(), id, str(row.get("processId")), (Date) row.get("deadline"));
                }
                handled++;
            }
        }
        return handled;
    }

    private int scanDomain(WorkDomain d, int graceMinutes, boolean remindEnabled) {

        String sql = "select " + d.pk + " id, Process_ID processId, Deadline deadline, Task_State state"
                + " from " + d.table
                + " where Deadline is not null and Finish_Time is null"
                + " and Task_State in ('1','2','3')"
                + " and Deadline < date_sub(now(), interval ? minute)"
                + " order by Deadline asc limit " + BATCH_LIMIT;
        List<Map<String, Object>> rows;
        try {
            rows = jdbcZ.queryForList(sql, graceMinutes);
        } catch (RuntimeException e) {
            log.warn("扫描 {} 失败：{}", d.table, e.toString());
            return 0;
        }
        int handled = 0;
        for (Map<String, Object> row : rows) {
            String id = str(row.get("id"));
            if (id == null) {
                continue;
            }
            if (claim(d.table, id, (Date) row.get("deadline"))) {
                mark(d, id);
                if (remindEnabled) {
                    remind(d.table, id, str(row.get("processId")), (Date) row.get("deadline"));
                }
                handled++;
            }
        }
        return handled;
    }

    private boolean claim(String source, String taskId, Date deadline) {
        String uniq = source + ":" + taskId + ":" + RULE_KEY + ":"
                + (deadline == null ? "-" : deadline.getTime());
        try {
            int n = jdbcZ.update(
                    "insert into task_timeout_ledger"
                            + " (uniq_key, task_source, task_id, rule_key, deadline, status, action)"
                            + " values (?, ?, ?, ?, ?, 'marked', 'mark')"
                            + " on duplicate key update id = id",
                    uniq, source, taskId, RULE_KEY, deadline);
            return n > 0;
        } catch (RuntimeException e) {
            log.warn("写超时台账失败 {} {}：{}", source, taskId, e.toString());
            return false;
        }
    }

    private void mark(WorkDomain d, String taskId) {
        if (!HAS_DELAY_FLAG.contains(d)) {
            return;
        }
        markDelay(d.table, d.pk, taskId);
    }

    private void markDelay(String table, String pk, String taskId) {
        try {
            jdbcZ.update("update " + table
                            + " set Is_Delay = 1, Delay_Reason = ?"
                            + " where " + pk + " = ? and (Is_Delay is null or Is_Delay = 0)",
                    "超时未完成（系统自动标记）", taskId);
        } catch (RuntimeException e) {
            log.warn("打标失败 {} {}：{}", table, taskId, e.toString());
        }
    }

    private void remind(String source, String taskId, String processId, Date deadline) {
        if (processId == null || processId.isBlank()) {
            return;
        }
        try {
            List<Map<String, Object>> tasks = bpm.activeTasks(processId);
            if (tasks.isEmpty()) {
                return;
            }
            Object engineTaskId = tasks.get(0).get("taskId");
            if (engineTaskId == null) {
                return;
            }
            boolean ok = bpm.systemComment(String.valueOf(engineTaskId),
                    "任务已超过要求完成时间（" + deadline + "），系统自动催办，请尽快处理");
            if (!ok) {
                log.warn("催办留痕未写入 {} {}：任务可能已办结", source, taskId);
            }
        } catch (RuntimeException e) {
            log.warn("催办留痕失败 {} {}：{}", source, taskId, e.toString());
        }
    }

    private Map<String, String> loadConfig() {
        Map<String, String> out = new LinkedHashMap<>();
        try {
            jdbcZ.queryForList(
                            "select config_key, config_value from sys_config where config_key like 'dispatch.timeout.%'")
                    .forEach(r -> out.put(String.valueOf(r.get("config_key")),
                            String.valueOf(r.get("config_value"))));
        } catch (RuntimeException e) {
            log.debug("读 sys_config 失败，用默认值：{}", e.toString());
        }
        return out;
    }

    private boolean acquireLease() {
        try {
            int n = jdbcZ.update(
                    "update task_timeout_lock set owner = ?,"
                            + " lease_until = date_add(now(), interval ? second)"
                            + " where lock_name = ? and lease_until < now()",
                    owner, LEASE_SECONDS, LOCK_NAME);
            return n > 0;
        } catch (RuntimeException e) {

            log.debug("抢锁失败，本轮跳过：{}", e.toString());
            return false;
        }
    }

    private void releaseLease() {
        try {
            jdbcZ.update("update task_timeout_lock set lease_until = '1970-01-01 00:00:00'"
                    + " where lock_name = ? and owner = ?", LOCK_NAME, owner);
        } catch (RuntimeException e) {
            log.debug("释放锁失败（租约会自然过期）：{}", e.toString());
        }
    }

    private static String buildOwner() {
        String host;
        try {
            host = InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            host = "unknown";
        }
        return host + ":" + ProcessHandle.current().pid();
    }

    private static int intOf(String v, int def) {
        if (v == null || v.isBlank()) {
            return def;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }
}
