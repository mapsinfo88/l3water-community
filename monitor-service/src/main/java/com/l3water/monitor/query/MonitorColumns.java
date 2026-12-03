package com.l3water.monitor.query;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.l3water.monitor.config.MonitorDbUrlPresentCondition;

@Component
@Conditional(MonitorDbUrlPresentCondition.class)
public class MonitorColumns {

    private final JdbcTemplate jdbc;
    private final Map<String, Set<String>> cache = new HashMap<>();

    public MonitorColumns(@Qualifier("monitorJdbcTemplate") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean has(String objectName, String column) {
        return columns(objectName).contains(column.toLowerCase(Locale.ROOT));
    }

    public boolean exists(String objectName) {
        return !columns(objectName).isEmpty();
    }

    private Set<String> columns(String objectName) {
        String key = objectName.toLowerCase(Locale.ROOT);
        return cache.computeIfAbsent(key, k -> {
            List<String> cols = jdbc.queryForList(
                    "SELECT LOWER(column_name) FROM information_schema.columns "
                            + "WHERE table_schema = DATABASE() AND LOWER(table_name) = ?",
                    String.class, k);
            return new TreeSet<>(cols);
        });
    }

}
