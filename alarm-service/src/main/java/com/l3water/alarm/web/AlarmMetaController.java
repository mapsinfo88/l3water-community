package com.l3water.alarm.web;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AlarmMetaController {

    private static final List<String> ROUTES = List.of("/alarm/selectAlarmInfoByMaxTime");

    private final ObjectProvider<JdbcTemplate> alarmJdbc;

    public AlarmMetaController(@Qualifier("alarmJdbcTemplate") ObjectProvider<JdbcTemplate> alarmJdbc) {
        this.alarmJdbc = alarmJdbc;
    }

    @RequestMapping({"/alarm/_routes", "/alarm/_routes.do", "/alarm/_routes.mvc"})
    public Map<String, Object> routes() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", "alarm-service");
        data.put("routeCount", ROUTES.size());
        data.put("businessCount", ROUTES.size());
        data.put("wire", "成功 {code,msg,data}（code=0）；异常兜底是 {result:fail,message}，"
                + "所以 HTTP 200 既不保证业务成功、也不保证路由存在");
        data.put("routes", new ArrayList<>(ROUTES));
        data.put("whereAreTheOthers", List.of(
                "报警转事件 makeEvent / doFile -> dispatch-service(8187) /vdms/alarmInfo/**",
                "报警阈值设置 alarmSetting -> system-service(8192) /vdms/alarmSetting/**"));
        return CodeEnvelope.success(data).toMap();
    }

    @GetMapping("/alarm/_selftest")
    public Map<String, Object> selftest() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", "alarm-service");
        data.put("routeCount", ROUTES.size());
        data.put("time", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        JdbcTemplate jdbc = alarmJdbc.getIfAvailable();
        if (jdbc == null) {
            data.put("dbBacked", false);
            data.put("hint", "NO alarm.datasource.url: 内存样例（profile=test），不得当真实报警数据用");
            return CodeEnvelope.success(data).toMap();
        }
        data.put("dbBacked", true);
        data.put("hint", "业务库 = productdata（L3_ALARM_DB_*），吊销表 = sjspipe（L3_ALARM_AUTH_DB_*）；"
                + "本端点只跑只读 count");
        data.put("dialect", dialectReport(jdbc));
        return CodeEnvelope.success(data).toMap();
    }

    private Map<String, Object> dialectReport(JdbcTemplate jdbc) {
        Map<String, Object> report = new LinkedHashMap<>();
        try {
            report.put("alarminfoTable", "alarminfo");
            report.put("alarminfoTotalRows", jdbc.queryForObject("select count(*) from alarminfo", Long.class));
            Timestamp max = jdbc.queryForObject("select max(Alarm_Time) from alarminfo", Timestamp.class);
            report.put("maxAlarmTimeRaw", max == null ? null : max.toString());

            report.put("latestBatchRows", jdbc.queryForObject(
                    "select count(*) from alarminfo where Alarm_Time = (select max(Alarm_Time) from alarminfo)",
                    Long.class));
            List<String> columns = jdbc.queryForList(
                    "select column_name from information_schema.columns"
                            + " where table_schema = database() and table_name = 'alarminfo'"
                            + " order by ordinal_position",
                    String.class);
            report.put("columns", columns);
            report.put("has_alarmStatus", columns.stream().anyMatch("alarm_status"::equalsIgnoreCase));
        } catch (DataAccessException e) {
            report.put("error", "数据库探测失败，请检查服务端日志");
        }
        return report;
    }
}
