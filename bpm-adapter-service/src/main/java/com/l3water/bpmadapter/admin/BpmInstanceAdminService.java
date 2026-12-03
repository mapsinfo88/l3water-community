package com.l3water.bpmadapter.admin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.l3water.act.ActRuntimeStore;
import com.l3water.bpmadapter.engine.MiniProcessEngine;

@Service
public class BpmInstanceAdminService {

    private final JdbcTemplate jdbc;
    private final MiniProcessEngine engine;
    private final String adminUsers;

    private final ActRuntimeStore act;

    public BpmInstanceAdminService(@Qualifier("bpmJdbcTemplate") JdbcTemplate jdbc,
                                   MiniProcessEngine engine,
                                   @Value("${l3.bpm.admin-users:}") String adminUsers) {
        this.jdbc = jdbc;
        this.engine = engine;
        this.adminUsers = adminUsers == null ? "" : adminUsers;
        this.act = new ActRuntimeStore(jdbc);
    }

    public Map<String, Object> detail(String processInstanceId) {
        Map<String, Object> proc = requireInstance(processInstanceId);
        boolean running = proc.get("endTime") == null;

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("processInstanceId", str(proc.get("processInstanceId")));
        data.put("businessKey", str(proc.get("businessKey")));
        data.put("procDefId", str(proc.get("procDefId")));
        data.put("processName", str(proc.get("processName")));
        data.put("startTime", str(proc.get("startTime")));
        data.put("endTime", str(proc.get("endTime")));
        data.put("startUserId", str(proc.get("startUserId")));
        data.put("deleteReason", str(proc.get("deleteReason")));
        data.put("ended", !running);
        data.put("suspended", running && isSuspended(processInstanceId));

        List<String> current = new ArrayList<>();
        if (running) {
            for (Map<String, Object> row : act.currentActIds(processInstanceId)) {
                String actId = str(row.get("actId"));
                if (actId != null && !actId.isBlank()) {
                    current.add(actId);
                }
            }
        }
        data.put("currentActIds", current);

        data.put("tasks", act.taskHistoryOf(processInstanceId));

        data.put("activities", act.activityHistoryOf(processInstanceId));

        data.put("variables", running ? act.variablesSnapshot(processInstanceId) : List.of());
        return data;
    }

    public Map<String, Object> terminate(String processInstanceId, String reason, String userId) {
        Map<String, Object> proc = requireInstance(processInstanceId);
        if (proc.get("endTime") != null) {
            throw new IllegalArgumentException("流程实例已结束，无需终止：" + processInstanceId);
        }
        assertOperator(proc, userId, "终止");
        String why = reason == null || reason.isBlank() ? "人工终止" : reason.trim();
        engine.terminate(processInstanceId, why);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("processInstanceId", processInstanceId);
        data.put("terminated", true);
        data.put("reason", why);
        return data;
    }

    public Map<String, Object> setSuspended(String processInstanceId, boolean suspend, String userId) {
        Map<String, Object> proc = requireInstance(processInstanceId);
        if (proc.get("endTime") != null) {
            throw new IllegalArgumentException("流程实例已结束，不能挂起或恢复：" + processInstanceId);
        }
        assertOperator(proc, userId, suspend ? "挂起" : "恢复");
        if (isSuspended(processInstanceId) == suspend) {
            Map<String, Object> same = new LinkedHashMap<>();
            same.put("processInstanceId", processInstanceId);
            same.put("suspended", suspend);
            same.put("changed", false);
            return same;
        }
        act.setSuspended(processInstanceId, suspend);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("processInstanceId", processInstanceId);
        data.put("suspended", suspend);
        data.put("changed", true);
        return data;
    }

    public boolean isSuspended(String processInstanceId) {
        return act.isSuspended(processInstanceId);
    }

    private Map<String, Object> requireInstance(String processInstanceId) {
        List<Map<String, Object>> rows = act.instanceSummary(processInstanceId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("流程实例不存在：" + processInstanceId);
        }
        return rows.get(0);
    }

    private void assertOperator(Map<String, Object> proc, String userId, String action) {
        String starter = str(proc.get("startUserId"));
        if (userId != null && !userId.isBlank()) {
            if (userId.equals(starter)) {
                return;
            }
            for (String admin : adminUsers.split(",")) {
                if (!admin.isBlank() && admin.trim().equals(userId)) {
                    return;
                }
            }
        }
        throw new IllegalArgumentException("无权" + action + "该实例：仅发起人本人或管理员可操作（当前登录人 "
                + (userId == null ? "匿名" : userId) + "）");
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

}
