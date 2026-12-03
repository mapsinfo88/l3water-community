package com.l3water.system.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LogController {

    private static final int MAX_PAGE_SIZE = 100;

    private final ObjectProvider<JdbcTemplate> jdbcProvider;

    public LogController(@Qualifier("systemJdbcTemplate") ObjectProvider<JdbcTemplate> jdbcProvider) {
        this.jdbcProvider = jdbcProvider;
    }

    @GetMapping("/system/log/login")
    public Map<String, Object> loginLog(@RequestParam(defaultValue = "1") int pageNo,
                                        @RequestParam(defaultValue = "20") int pageSize,
                                        @RequestParam(required = false) String username,
                                        @RequestParam(required = false) Integer success,
                                        @RequestParam(required = false) String from,
                                        @RequestParam(required = false) String to) {
        JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        if (jdbc == null) {
            return page(0, List.of());
        }
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (username != null && !username.isBlank()) {
            where.append(" AND USERNAME LIKE ?");
            args.add("%" + username.trim() + "%");
        }
        if (success != null) {
            where.append(" AND SUCCESS = ?");
            args.add(success);
        }
        if (from != null && !from.isBlank()) {
            where.append(" AND LOGIN_TIME >= ?");
            args.add(from);
        }
        if (to != null && !to.isBlank()) {
            where.append(" AND LOGIN_TIME < DATE_ADD(?, INTERVAL 1 DAY)");
            args.add(to);
        }
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_login_log" + where, Integer.class, args.toArray());
        int size = clamp(pageSize);
        int offset = Math.max(0, (Math.max(1, pageNo) - 1) * size);
        List<Object> listArgs = new ArrayList<>(args);
        listArgs.add(size);
        listArgs.add(offset);
        List<Map<String, Object>> list = jdbc.queryForList(
                "SELECT ID AS id, USERNAME AS username, USER_ID AS userId,"
                        + " DATE_FORMAT(LOGIN_TIME,'%Y-%m-%d %H:%i:%s') AS loginTime,"
                        + " IP AS ip, USER_AGENT AS userAgent, SUCCESS AS success, REASON AS reason"
                        + " FROM sys_login_log" + where
                        + " ORDER BY LOGIN_TIME DESC LIMIT ? OFFSET ?",
                listArgs.toArray());
        return page(total == null ? 0 : total, list);
    }

    @GetMapping("/system/log/operation")
    public Map<String, Object> operationLog(@RequestParam(defaultValue = "1") int pageNo,
                                            @RequestParam(defaultValue = "20") int pageSize,
                                            @RequestParam(required = false) String username,
                                            @RequestParam(required = false) String module,
                                            @RequestParam(required = false) String action,
                                            @RequestParam(required = false) String from,
                                            @RequestParam(required = false) String to) {
        JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        if (jdbc == null) {
            return page(0, List.of());
        }
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (username != null && !username.isBlank()) {
            where.append(" AND USERNAME LIKE ?");
            args.add("%" + username.trim() + "%");
        }
        if (module != null && !module.isBlank()) {
            where.append(" AND MODULE = ?");
            args.add(module.trim());
        }
        if (action != null && !action.isBlank()) {
            where.append(" AND ACTION = ?");
            args.add(action.trim());
        }
        if (from != null && !from.isBlank()) {
            where.append(" AND OPER_TIME >= ?");
            args.add(from);
        }
        if (to != null && !to.isBlank()) {
            where.append(" AND OPER_TIME < DATE_ADD(?, INTERVAL 1 DAY)");
            args.add(to);
        }
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_operation_log" + where, Integer.class, args.toArray());
        int size = clamp(pageSize);
        int offset = Math.max(0, (Math.max(1, pageNo) - 1) * size);
        List<Object> listArgs = new ArrayList<>(args);
        listArgs.add(size);
        listArgs.add(offset);
        List<Map<String, Object>> list = jdbc.queryForList(
                "SELECT ID AS id, USER_ID AS userId, USERNAME AS username,"
                        + " DATE_FORMAT(OPER_TIME,'%Y-%m-%d %H:%i:%s') AS operTime,"
                        + " MODULE AS module, ACTION AS action, TARGET AS target, METHOD AS method,"
                        + " URI AS uri, IP AS ip, RESULT AS result, STATUS_CODE AS statusCode, COST_MS AS costMs"
                        + " FROM sys_operation_log" + where
                        + " ORDER BY OPER_TIME DESC LIMIT ? OFFSET ?",
                listArgs.toArray());
        return page(total == null ? 0 : total, list);
    }

    private static Map<String, Object> page(int total, List<?> list) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("total", total);
        m.put("list", list);
        return m;
    }

    private static int clamp(int pageSize) {
        if (pageSize <= 0) {
            return 20;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }
}
