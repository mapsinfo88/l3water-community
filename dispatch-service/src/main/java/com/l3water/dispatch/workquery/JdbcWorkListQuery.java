package com.l3water.dispatch.workquery;

import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import com.l3water.dispatch.config.DispatchDbUrlPresentCondition;
import com.l3water.dispatch.work.WorkDomain;

@Component
@Conditional(DispatchDbUrlPresentCondition.class)
public class JdbcWorkListQuery implements WorkQueryPort {

    private static final Map<String, String> ADDR_COLUMN = Map.of(
            "work_leak", "Leak_addr",
            "work_equip", "Addr",
            "work_repair", "Addr",
            "work_illrunwater", "Addr",
            "work_location", "Location_Addr",
            "work_watersupply", "Addr");

    private static final Map<String, String> CODE_COLUMN = Map.of(
            "work_leak", "Code",
            "work_equip", "Code",
            "work_repair", "Code",
            "work_illrunwater", "Code",
            "work_location", "Code",
            "work_watersupply", "Code");

    private static final Map<String, String> OPERATOR_COLUMN = Map.of(
            "work_leak", "Operator",
            "work_equip", "Operator",
            "work_repair", "Operator",
            "work_illrunwater", "Operator",
            "work_location", "Operator",
            "work_watersupply", "Operator");

    private static final Map<String, String> BATCH_NUM_COLUMN = Map.of(
            "work_leak", "Batch_Num",
            "work_equip", "Batch_Num",
            "work_repair", "Batch_Num",
            "work_illrunwater", "Batch_Num",
            "work_location", "Batch_Num",
            "work_watersupply", "Batch_Num");

    private static final RowMapper<Map<String, Object>> LABEL_MAPPER = (rs, n) -> {
        Map<String, Object> m = new LinkedHashMap<>();
        ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            m.put(md.getColumnLabel(i), rs.getObject(i));
        }
        return m;
    };

    private final JdbcTemplate jdbc;

    @Autowired
    public JdbcWorkListQuery(JdbcTemplate dispatchJdbcTemplate) {
        this.jdbc = dispatchJdbcTemplate;
    }

    @Override
    public Page list(WorkDomain d, Filters f, int pageNo, int pageSize) {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();

        if (f != null) {
            if (f.taskStatuses() != null && !f.taskStatuses().isEmpty()) {
                Set<String> valid = new LinkedHashSet<>();
                for (String s : f.taskStatuses()) {
                    if (VALID_STATUSES.contains(s.trim())) {
                        valid.add(s.trim());
                    }
                }
                if (!valid.isEmpty()) {
                    where.append(" and Task_State in (")
                            .append(String.join(",", java.util.Collections.nCopies(valid.size(), "?")))
                            .append(")");
                    args.addAll(valid);
                }
            }
            if (f.startTime() != null) {
                where.append(" and Send_Time >= ?");
                args.add(parseTime(f.startTime()));
            }
            if (f.endTime() != null) {
                where.append(" and Send_Time <= ?");
                args.add(parseTime(f.endTime()));
            }
            if (f.keyword() != null && !f.keyword().isBlank()) {
                String addr = ADDR_COLUMN.getOrDefault(d.table, d.pk);
                String codeCol = CODE_COLUMN.get(d.table);
                String like = "%" + f.keyword().trim() + "%";
                StringBuilder kb = new StringBuilder(" and (");
                kb.append(d.pk).append(" like ? or ").append(addr).append(" like ?");
                args.add(like);
                args.add(like);
                if (codeCol != null) {
                    kb.append(" or ").append(codeCol).append(" like ?");
                    args.add(like);
                }
                kb.append(")");
                where.append(kb);
            }

            if (f.operators() != null && !f.operators().isEmpty()) {
                String opCol = OPERATOR_COLUMN.get(d.table);
                if (opCol != null) {
                    where.append(" and ").append(opCol).append(" in (")
                            .append(String.join(",", java.util.Collections.nCopies(f.operators().size(), "?")))
                            .append(")");
                    args.addAll(f.operators());
                }
            }
        }
        String order = " order by Send_Time desc, " + d.pk + " desc";

        Long total = jdbc.queryForObject("select count(*) from " + d.table + where, Long.class, args.toArray());

        List<Map<String, Object>> rows = jdbc.query(
                selectSql(d.table) + where + order + " limit ? offset ?",
                LABEL_MAPPER,
                append(args, pageSize, (long) (pageNo - 1) * pageSize).toArray());

        int pages = (int) ((total + pageSize - 1) / pageSize);
        return new Page(rows, pageNo, pageSize, total == null ? 0 : total, pages);
    }

    private static String selectSql(String table) {
        return selectSql(table, null);
    }

    private static String selectSql(String table, String extraSelect) {
        String opCol = OPERATOR_COLUMN.get(table);
        StringBuilder sb = new StringBuilder("select t.*");
        if (opCol != null) {
            sb.append(", (select REALNAME from sys_user where ID = t.")
                    .append(opCol).append(") as OperatorName");
        }
        if (extraSelect != null) {
            sb.append(", ").append(extraSelect);
        }
        sb.append(" from ").append(table).append(" t");
        return sb.toString();
    }

    private static String detailSelectSql(String table) {
        String batchCol = BATCH_NUM_COLUMN.get(table);
        String expr = batchCol == null ? "NULL" : "t." + batchCol;
        return selectSql(table, expr + " as batch_num");
    }

    @Override
    public Map<String, Object> detail(WorkDomain d, String id) {
        List<Map<String, Object>> rows = jdbc.query(
                detailSelectSql(d.table) + " where " + d.pk + " = ?", LABEL_MAPPER, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static List<Object> append(List<Object> args, Object... more) {
        List<Object> out = new ArrayList<>(args);
        for (Object o : more) {
            out.add(o);
        }
        return out;
    }

    static java.sql.Timestamp parseTime(String raw) {
        String v = raw.trim();
        try {
            if (v.length() == 10) {
                return java.sql.Timestamp.valueOf(v + " 00:00:00");
            }
            if (v.length() == 19) {
                return java.sql.Timestamp.valueOf(v);
            }
        } catch (IllegalArgumentException ignored) {

        }
        throw new IllegalArgumentException("时间格式转换发生异常！");
    }
}
