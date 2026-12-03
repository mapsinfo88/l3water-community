package com.l3water.bpmadapter.admin;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BpmAgentAdminService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbc;

    public BpmAgentAdminService(@Qualifier("bpmJdbcTemplate") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> listRules(String userId) {
        List<Map<String, Object>> rules = jdbc.queryForList(
                "select AGENTID agentId, USERID userId, STARTTIME startTime, ENDTIME endTime,"
                        + " AGENTUSERIDS agentUserIdsRaw, ISENABLE isEnable, ISGLOBAL isGlobal,"
                        + " CREATTIME createTime, UPDATETIME updateTime"
                        + " from sys_user_agent where USERID = ? order by CREATTIME desc", userId);
        String now = now();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> rule : rules) {
            String agentId = str(rule.get("agentId"));
            List<String> ids = splitIds(str(rule.get("agentUserIdsRaw")));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("agentId", agentId);
            row.put("startTime", rule.get("startTime"));
            row.put("endTime", rule.get("endTime"));
            row.put("agentUserIds", ids);
            row.put("agentNames", userNames(ids));
            row.put("enabled", "1".equals(str(rule.get("isEnable"))));
            row.put("global", "1".equals(str(rule.get("isGlobal"))));
            row.put("activeNow", enabledAndInWindow(rule, now));
            row.put("createTime", rule.get("createTime"));
            row.put("updateTime", rule.get("updateTime"));
            List<Map<String, Object>> versions = versions(agentId);
            row.put("versionIds", versions.stream().map(v -> v.get("versionId")).toList());
            row.put("versionLabels", versions.stream().map(v -> v.get("label")).toList());
            out.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", out);
        return data;
    }

    @Transactional
    public Map<String, Object> saveRule(Map<String, Object> body, String userId) {
        String agentId = trimToNull(body == null ? null : body.get("agentId"));
        List<String> agentUserIds = agentIds(body);
        if (agentUserIds.isEmpty()) {
            throw new IllegalArgumentException("至少选择一个代理人");
        }
        if (agentUserIds.contains(userId)) {
            throw new IllegalArgumentException("不能把自己设为代理人");
        }
        requireUsers(agentUserIds);

        String startTime = requiredTime(body, "startTime", "生效开始时间");
        String endTime = requiredTime(body, "endTime", "生效结束时间");
        if (startTime.compareTo(endTime) >= 0) {
            throw new IllegalArgumentException("生效开始时间必须早于结束时间");
        }

        boolean global = bool(body == null ? null : body.get("global"), true);
        List<String> versionIds = stringList(body == null ? null : body.get("versionIds"));
        if (!global) {
            if (versionIds.isEmpty()) {
                throw new IllegalArgumentException("非全局代理必须至少选择一个流程版本");
            }
            requireVersions(versionIds);
        } else {
            versionIds = List.of();
        }
        boolean enabled = bool(body == null ? null : body.get("enabled"), true);
        String now = now();

        String finalAgentId;
        if (agentId == null) {
            finalAgentId = UUID.randomUUID().toString();
            jdbc.update("insert into sys_user_agent (AGENTID, USERID, STARTTIME, ENDTIME, AGENTUSERIDS,"
                            + " CREATTIME, UPDATETIME, ISENABLE, ISGLOBAL) values (?,?,?,?,?,?,?,?,?)",
                    finalAgentId, userId, startTime, endTime, String.join(",", agentUserIds),
                    now, now, enabled ? "1" : "0", global ? "1" : "0");
        } else {
            requireOwned(agentId, userId);
            finalAgentId = agentId;
            jdbc.update("update sys_user_agent set STARTTIME = ?, ENDTIME = ?, AGENTUSERIDS = ?,"
                            + " UPDATETIME = ?, ISENABLE = ?, ISGLOBAL = ? where AGENTID = ? and USERID = ?",
                    startTime, endTime, String.join(",", agentUserIds),
                    now, enabled ? "1" : "0", global ? "1" : "0", agentId, userId);
            jdbc.update("delete from sys_user_agent_version where AGENTID = ?", agentId);
        }
        for (String versionId : versionIds) {
            jdbc.update("insert into sys_user_agent_version (ID, AGENTID, VERSIONID) values (?,?,?)",
                    UUID.randomUUID().toString(), finalAgentId, versionId);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("agentId", finalAgentId);
        return data;
    }

    @Transactional
    public Map<String, Object> deleteRule(String agentId, String userId) {
        requireOwned(agentId, userId);
        jdbc.update("delete from sys_user_agent_version where AGENTID = ?", agentId);
        jdbc.update("delete from sys_user_agent where AGENTID = ? and USERID = ?", agentId, userId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("agentId", agentId);
        data.put("deleted", true);
        return data;
    }

    public Map<String, Object> toggleRule(String agentId, Object enabledValue, String userId) {
        requireOwned(agentId, userId);
        boolean enabled = bool(enabledValue, true);
        jdbc.update("update sys_user_agent set ISENABLE = ?, UPDATETIME = ? where AGENTID = ? and USERID = ?",
                enabled ? "1" : "0", now(), agentId, userId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("agentId", agentId);
        data.put("enabled", enabled);
        return data;
    }

    private void requireOwned(String agentId, String userId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from sys_user_agent where AGENTID = ? and USERID = ?",
                Integer.class, agentId, userId);
        if (n == null || n == 0) {
            throw new IllegalArgumentException("代理规则不存在或不属于当前用户：" + agentId);
        }
    }

    private void requireUsers(List<String> ids) {
        for (String id : ids) {
            Integer n = jdbc.queryForObject(
                    "select count(*) from sys_user where ID = ?", Integer.class, id);
            if (n == null || n == 0) {
                throw new IllegalArgumentException("代理人不存在：" + id);
            }
        }
    }

    private void requireVersions(List<String> versionIds) {
        for (String versionId : versionIds) {
            Integer n = jdbc.queryForObject(
                    "select count(*) from bpm_definition_version where VERSIONID = ?",
                    Integer.class, versionId);
            if (n == null || n == 0) {
                throw new IllegalArgumentException("流程版本不存在：" + versionId);
            }
        }
    }

    private static String requiredTime(Map<String, Object> body, String key, String label) {
        String value = trimToNull(body == null ? null : body.get(key));
        if (value == null) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        try {
            LocalDateTime.parse(value, FMT);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(label + "格式必须是 yyyy-MM-dd HH:mm:ss：" + value);
        }
        return value;
    }

    private static boolean bool(Object value, boolean fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        String text = String.valueOf(value).trim();
        return "1".equals(text) || "true".equalsIgnoreCase(text) || "yes".equalsIgnoreCase(text);
    }

    @SuppressWarnings("unchecked")
    private static List<String> agentIds(Map<String, Object> body) {
        return stringList(body == null ? null : body.get("agentUserIds"));
    }

    @SuppressWarnings("unchecked")
    private static List<String> stringList(Object value) {
        Set<String> out = new LinkedHashSet<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                String text = trimToNull(item);
                if (text != null) {
                    out.add(text);
                }
            }
        } else {
            String text = trimToNull(value);
            if (text != null) {
                for (String part : text.split(",")) {
                    String item = part.trim();
                    if (!item.isEmpty()) {
                        out.add(item);
                    }
                }
            }
        }
        return new ArrayList<>(out);
    }

    private List<String> splitIds(String raw) {
        return stringList(raw);
    }

    private List<String> userNames(List<String> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        String in = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select REALNAME realName from sys_user where ID in (" + in + ")", ids.toArray());
        List<String> names = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String name = trimToNull(row.get("realName"));
            if (name != null) {
                names.add(name);
            }
        }
        return names;
    }

    private List<Map<String, Object>> versions(String agentId) {
        return jdbc.queryForList(
                "select av.VERSIONID versionId,"
                        + " concat(coalesce(d.SUBJECT, av.VERSIONID), ' v', coalesce(v.VERSION, '?')) label"
                        + " from sys_user_agent_version av"
                        + " join bpm_definition_version v on v.VERSIONID = av.VERSIONID"
                        + " left join bpm_definition d on d.DEFID = v.DEFID"
                        + " where av.AGENTID = ? order by d.SUBJECT, v.VERSION", agentId);
    }

    private static boolean enabledAndInWindow(Map<String, Object> rule, String now) {
        if (!"1".equals(str(rule.get("isEnable")))) {
            return false;
        }
        String start = str(rule.get("startTime"));
        String end = str(rule.get("endTime"));
        boolean afterStart = start == null || start.isBlank() || start.compareTo(now) <= 0;
        boolean beforeEnd = end == null || end.isBlank() || end.compareTo(now) >= 0;
        return afterStart && beforeEnd;
    }

    private static String now() {
        return LocalDateTime.now().format(FMT);
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String trimToNull(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }
}
