package com.l3water.dispatch.web;

import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AlarmPageController {

    private static final String DEFAULT_URL =
            "jdbc:mysql://127.0.0.1:3306/productdata?useUnicode=true&characterEncoding=UTF-8"
                    + "&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai";
    private static final String DEFAULT_USER = "scada";

    private static final String DEFAULT_PWD = "";

    private static final int MAX_PAGE_SIZE = 200;

    private static final String TABLE = "productdata.alarminfo";
    private static final String SELECT_COLS =
            "ID, Alarm_Code, Alarm_Name, Alarm_Item, Alarm_Time, Alarm_Value, Alarm_Status";

    private static final RowMapper<Map<String, Object>> LABEL_MAPPER = (rs, n) -> {
        Map<String, Object> m = new LinkedHashMap<>();
        ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            m.put(md.getColumnLabel(i), rs.getObject(i));
        }
        return m;
    };

    private final JdbcTemplate jdbc;

    public AlarmPageController() {
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName("com.mysql.cj.jdbc.Driver");
        ds.setUrl(env("L3_ALARM_DB_URL", DEFAULT_URL));
        ds.setUsername(env("L3_ALARM_DB_USER", DEFAULT_USER));
        ds.setPassword(env("L3_ALARM_DB_PWD", DEFAULT_PWD));
        this.jdbc = new JdbcTemplate(ds);
    }

    @RequestMapping({"/alarmInfo/listPage", "/alarmInfo/listPage.do", "/alarmInfo/listPage.mvc"})
    public Map<String, Object> listPage(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "pageSize", defaultValue = "20") int pageSize,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "alarmTimeStart", required = false) String alarmTimeStart,
            @RequestParam(value = "alarmTimeEnd", required = false) String alarmTimeEnd) {
        int limit = pageSize > 0 ? Math.min(pageSize, MAX_PAGE_SIZE) : 20;
        long offset = (long) (page > 0 ? page - 1 : 0) * limit;
        try {
            StringBuilder where = new StringBuilder(" where 1=1");
            List<Object> args = new ArrayList<>();

            Integer st = parseStatus(status);
            if (st == null) {

            } else if (st == 0) {
                where.append(" and Alarm_Status is null");
            } else {
                where.append(" and Alarm_Status = ?");
                args.add(st);
            }
            if (keyword != null && !keyword.isBlank()) {
                String like = "%" + keyword.trim() + "%";
                where.append(" and (Alarm_Name like ? or Alarm_Item like ? or Alarm_Code like ?)");
                args.add(like);
                args.add(like);
                args.add(like);
            }

            boolean hasStart = alarmTimeStart != null && !alarmTimeStart.isBlank();
            boolean hasEnd = alarmTimeEnd != null && !alarmTimeEnd.isBlank();
            if (hasStart) {
                where.append(" and Alarm_Time >= ?");
                args.add(alarmTimeStart.trim());
            }
            if (hasEnd) {
                where.append(" and Alarm_Time <= ?");
                args.add(alarmTimeEnd.trim());
            }
            if (!hasStart && !hasEnd) {
                where.append(" and Alarm_Time >= date_sub(now(), interval 60 second)");
            }
            Long total = jdbc.queryForObject(
                    "select count(*) from " + TABLE + where, Long.class, args.toArray());
            List<Map<String, Object>> rows = jdbc.query(
                    "select " + SELECT_COLS + " from " + TABLE + where
                            + " order by Alarm_Time desc, ID desc limit ? offset ?",
                    LABEL_MAPPER,
                    append(args, limit, offset).toArray());
            return envelope(0, "success", rows, total == null ? 0L : total);
        } catch (Exception e) {

            String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return envelope(0, "报警数据源不可用，已降级为空列表：" + reason,
                    Collections.<Map<String, Object>>emptyList(), 0L);
        }
    }

    private static Integer parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            int v = Integer.parseInt(raw.trim());
            if (v == 0 || v == 1 || v == 2) {
                return v;
            }
            return null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static List<Object> append(List<Object> args, Object... more) {
        List<Object> out = new ArrayList<>(args);
        Collections.addAll(out, more);
        return out;
    }

    private static Map<String, Object> envelope(int code, String msg,
                                                List<Map<String, Object>> dataList, long total) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", dataList);
        data.put("total", total);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", code);
        r.put("msg", msg);
        r.put("data", data);
        return r;
    }

    private static String env(String key, String def) {
        String v = System.getenv(key);
        return v == null || v.isBlank() ? def : v;
    }
}
