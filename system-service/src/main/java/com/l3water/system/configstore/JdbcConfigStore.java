package com.l3water.system.configstore;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.l3water.system.config.SystemDbUrlPresentCondition;

@Component
@Primary
@Conditional(SystemDbUrlPresentCondition.class)
public class JdbcConfigStore implements ConfigStore {

    private final JdbcTemplate jdbc;

    public JdbcConfigStore(JdbcTemplate systemJdbcTemplate) {
        this.jdbc = systemJdbcTemplate;
    }

    @Override
    public List<Map<String, Object>> listAll() {
        return jdbc.query(
                "select config_key as configKey, config_value as configValue, config_desc as configDesc, "
                        + "module, value_type as valueType, hot, updated_by as updatedBy, "
                        + "updated_at as updatedAt from sys_config order by module, config_key",
                (rs, n) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("configKey", rs.getString("configKey"));
                    m.put("configValue", rs.getString("configValue"));
                    m.put("configDesc", rs.getString("configDesc"));
                    m.put("module", rs.getString("module"));
                    m.put("valueType", rs.getString("valueType"));
                    m.put("hot", rs.getInt("hot"));
                    m.put("updatedBy", rs.getString("updatedBy"));
                    m.put("updatedAt", rs.getTimestamp("updatedAt") == null
                            ? null : rs.getTimestamp("updatedAt").toString());
                    return m;
                });
    }

    @Override
    public String getValue(String configKey) {
        List<String> rows = jdbc.queryForList(
                "select config_value from sys_config where config_key = ?", String.class, configKey);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public int updateValue(String configKey, String configValue, String updatedBy) {
        return jdbc.update(
                "update sys_config set config_value = ?, updated_by = ? where config_key = ?",
                configValue, updatedBy, configKey);
    }
}
