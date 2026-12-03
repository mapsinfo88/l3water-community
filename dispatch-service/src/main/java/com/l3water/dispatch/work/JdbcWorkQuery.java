package com.l3water.dispatch.work;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.l3water.dispatch.config.DispatchDbUrlPresentCondition;

@Component
@Conditional(DispatchDbUrlPresentCondition.class)
public class JdbcWorkQuery implements WorkQueryPort {

    private static final Map<String, Set<String>> COLUMN_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Integer> LENGTH_CACHE = new ConcurrentHashMap<>();

    private final JdbcTemplate jdbc;
    private final com.l3water.connector.mapping.SqlMapping writeMapping;

    @Autowired
    public JdbcWorkQuery(JdbcTemplate dispatchJdbcTemplate,
                         @Value("${l3.work.write.mapping:mappings/demo-work-order.yaml}") String mappingLocation) {
        this.jdbc = dispatchJdbcTemplate;
        this.writeMapping = com.l3water.connector.mapping.YamlMappingLoader.loadByLocation(mappingLocation);
    }

    @Override
    public Map<String, Object> selectRow(WorkDomain d, String id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select * from " + d.table + " where " + d.pk + " = ?", id);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> row = new LinkedHashMap<>();
        rows.get(0).forEach((k, v) -> row.put(k.toLowerCase(), v));
        return row;
    }

    @Override
    public int updateRow(WorkDomain d, String id, Map<String, Object> cols) {
        Set<String> allowed = columns(d);
        List<String> setCols = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        for (Map.Entry<String, Object> e : cols.entrySet()) {
            String k = e.getKey().toLowerCase();
            if (!allowed.contains(k) || k.equals(d.pk.toLowerCase())) {
                continue;
            }
            setCols.add(k);
            args.add(e.getValue());
        }

        String sql = com.l3water.connector.mapping.WriteSqlCompiler.updateSql(
                writeMapping, d.table, d.pk, setCols);
        if (sql == null) {
            return 0;
        }
        args.add(id);
        return jdbc.update(sql, args.toArray());
    }

    @Override
    public int replaceCutWaterReasons(String cutWaterId, List<String> reasonTypes) {
        jdbc.update(writeSql("cutWaterReasonDelete"), cutWaterId);
        int n = 0;
        for (String type : reasonTypes) {
            n += jdbc.update(writeSql("cutWaterReasonInsert"), cutWaterId, type);
        }
        return n;
    }

    @Override
    public int insertRow(WorkDomain d, Map<String, Object> cols) {
        Set<String> allowed = columns(d);
        List<String> names = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        for (Map.Entry<String, Object> e : cols.entrySet()) {
            String k = e.getKey().toLowerCase();

            if (!allowed.contains(k) || e.getValue() == null) {
                continue;
            }
            names.add(k);
            args.add(e.getValue());
        }
        String sql = com.l3water.connector.mapping.WriteSqlCompiler.insertSql(
                writeMapping, d.table, names);
        if (sql == null) {

            return 0;
        }
        return jdbc.update(sql, args.toArray());
    }

    @Override
    public Set<String> columns(WorkDomain d) {
        return COLUMN_CACHE.computeIfAbsent(d.table, t -> {
            List<String> list = jdbc.queryForList(
                    "select column_name from information_schema.columns"
                            + " where table_schema = database() and table_name = ?", String.class, t);
            Set<String> set = new LinkedHashSet<>();
            list.forEach(c -> set.add(c.toLowerCase()));
            return set;
        });
    }

    @Override
    public int columnLength(WorkDomain d, String column) {
        return LENGTH_CACHE.computeIfAbsent(d.table + "." + column.toLowerCase(), k -> {
            List<Integer> lens = jdbc.queryForList(
                    "select character_maximum_length from information_schema.columns"
                            + " where table_schema = database() and table_name = ? and column_name = ?",
                    Integer.class, d.table, column.toLowerCase());

            return lens.isEmpty() || lens.get(0) == null ? Integer.MAX_VALUE : lens.get(0);
        });
    }

    @Override
    public int updateEventAfterSend(String eventId, String sendType, Date sendTime) {
        if (sendType == null) {
            return jdbc.update(writeSql("eventSendNoType"), sendTime, eventId);
        }
        return jdbc.update(writeSql("eventSendWithType"), sendTime, sendType, eventId);
    }

    @Override
    public int updateEventFinishTime(String eventId, Date finishTime) {
        return jdbc.update(writeSql("eventFinishTime"), finishTime, eventId);
    }

    @Override
    public int linkParent(WorkDomain parentDomain, String parentId, String childColumn, String childId) {
        if (!columns(parentDomain).contains(childColumn.toLowerCase())) {

            return 0;
        }
        String sql = com.l3water.connector.mapping.WriteSqlCompiler.updateSql(
                writeMapping, parentDomain.table, parentDomain.pk,
                List.of(childColumn.toLowerCase()));
        return jdbc.update(sql, childId, parentId);
    }

    @Override
    public String nextBatchNum() {
        return new SimpleDateFormat("yyyyMMddHHmmss").format(new Date())
                + String.format("%03d", (int) (Math.random() * 1000));
    }

    @Override
    public int insertAttachment(Map<String, Object> a) {
        return jdbc.update(writeSql("attachmentInsert"),
                a.get("id"), a.get("batchNum"), a.get("fileName"), a.get("fileSuffix"),
                a.get("path"), a.get("fromUser"), a.get("createTime"));
    }

    @Override
    public List<String> attachmentsOf(String batchNum) {
        return jdbc.queryForList(querySql("attachmentNames"), String.class, batchNum);
    }

    private String writeSql(String name) {
        String sql = writeMapping.writes().get(name);
        if (sql == null) {
            throw new IllegalStateException("映射缺少 writes." + name + "，可用："
                    + writeMapping.writes().keySet());
        }
        return sql;
    }

    private String querySql(String name) {
        String sql = writeMapping.queries().get(name);
        if (sql == null) {
            throw new IllegalStateException("映射缺少 queries." + name + "，可用："
                    + writeMapping.queries().keySet());
        }
        return sql;
    }
}
