package com.l3water.kpi.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

@Service
public class KpiService {

    private final JdbcTemplate jdbc;

    private final Map<String, String> personIdByName;

    public KpiService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.personIdByName = loadPersonMap();
    }

    private Map<String, String> loadPersonMap() {
        try {
            List<Map<String, Object>> rows =
                    jdbc.queryForList("select ID, REALNAME from sys_user");
            return rows.stream()
                    .filter(r -> r.get("REALNAME") != null && r.get("ID") != null)
                    .collect(Collectors.toMap(
                            r -> String.valueOf(r.get("REALNAME")),
                            r -> String.valueOf(r.get("ID")),
                            (a, b) -> a));
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    private record Def(String view, String nameCol, String idCol, String numCol, String denCol,
                       boolean hasSender, boolean dispatch, boolean rebackOnly) {}

    private final Map<String, Def> DEFS = Map.of(
        "repairTimely", new Def("workRepar_month_kpi_v", "REPAIR_MAN", null,
                "FINISH_TASK_TIMES", "TOTAL_TASK_TIMES", true, false, false),
        "leakTimely", new Def("leak_month_kpi_v", "LEAK_MAN", "leak_Man_id",
                "FINISH_TASK_TIMES", "TOTAL_TASK_TIMES", false, false, false),
        "valveTimely", new Def("fmrykh_kpi_v", "VALVE_MAN", null,
                "FINISH_TASK_TIMES", "TOTAL_TASK_TIMES", true, false, false),
        "inspectionAbnormal", new Def("workill_month_kpi_v", "DISPATCH_MAN", null,
                "FINISH_TASK_TIMES", "TOTAL_TASK_TIMES", true, false, false),
        "inspectionFinish", new Def("routing_month_kpi_v", "USERNAME", "Routing_Man",
                "TASK_TIMES", "TOTAL_TASK_TIMES", false, false, false),
        "dispatchEvent", new Def("dispatch_eventdeal_kpi_v", "DISPATCH_MAN", null,
                "QUALIFIED_ORDER", "ORDER_TOTALS", true, true, false),
        "dispatchReback", new Def("dispatch_eventdeal_kpi_v", "DISPATCH_MAN", null,
                null, "ORDER_TOTALS", true, true, true)
    );

    public List<Map<String, Object>> report(String type, String monthStart, String monthEnd) {
        Def def = DEFS.get(type);
        if (def == null) {
            throw new IllegalArgumentException("unknown report type: " + type);
        }
        String end = (monthEnd == null || monthEnd.isBlank()) ? monthStart : monthEnd;
        String sql = "select * from " + def.view() + " where month >= ? and month <= ? order by month";
        RowMapper<Map<String, Object>> rm = (rs, i) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("personName", rs.getString(def.nameCol()));
            String personId;
            if (def.idCol() != null) {
                personId = rs.getString(def.idCol());
            } else {
                String name = rs.getString(def.nameCol());
                personId = (name != null) ? personIdByName.get(name) : null;
            }
            m.put("personId", personId);
            if (def.hasSender()) {
                m.put("sender", rs.getString("Sender"));
            }
            m.put("month", rs.getString("month"));
            m.put("checkType", rs.getString("CHECK_TYPE"));
            BigDecimal num = def.numCol() != null ? rs.getBigDecimal(def.numCol()) : null;
            BigDecimal den = rs.getBigDecimal(def.denCol());
            if (!def.rebackOnly()) {
                m.put(numKey(def), num);
                m.put(denKey(def), den);
                m.put("rate", ratio(num, den));
            }
            if (def.dispatch()) {
                BigDecimal reback = rs.getBigDecimal("REBACK_TIMES");
                m.put("rebackTimes", reback);
                m.put("rebackRate", ratio(reback, den));
            }
            return m;
        };
        return jdbc.query(sql, rm, monthStart, end);
    }

    private String numKey(Def d) {
        return switch (d.numCol()) {
            case "FINISH_TASK_TIMES" -> "finishTaskTimes";
            case "TASK_TIMES" -> "taskTimes";
            case "QUALIFIED_ORDER" -> "qualifiedOrder";
            default -> "numerator";
        };
    }

    private String denKey(Def d) {
        return "TOTAL_TASK_TIMES".equals(d.denCol()) ? "totalTaskTimes" : "orderTotals";
    }

    private static Double ratio(BigDecimal n, BigDecimal d) {
        if (n == null || d == null || d.signum() == 0) {
            return null;
        }
        return n.divide(d, 4, RoundingMode.HALF_UP).doubleValue();
    }
}
