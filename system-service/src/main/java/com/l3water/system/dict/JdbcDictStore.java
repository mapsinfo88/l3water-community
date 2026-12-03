package com.l3water.system.dict;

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
public class JdbcDictStore implements DictStore {

    private static final Map<String, String> ACTIVE_TYPES = activeTypes();

    private static Map<String, String> activeTypes() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("TASKSTATUS", "任务状态");
        m.put("EVENTLEVEL", "事件等级");
        m.put("EVENTSOURCE", "事件来源");
        m.put("ROUTING_TYPE", "巡检计划类型");
        return m;
    }

    private final JdbcTemplate jdbc;

    public JdbcDictStore(JdbcTemplate systemJdbcTemplate) {
        this.jdbc = systemJdbcTemplate;
    }

    @Override
    public List<Map<String, Object>> listTypes() {

        List<Map<String, Object>> out = new java.util.ArrayList<>();
        for (Map.Entry<String, String> e : ACTIVE_TYPES.entrySet()) {
            Integer n = jdbc.queryForObject(
                    "select count(*) from systemparam where Param_Type = ?", Integer.class, e.getKey());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("paramType", e.getKey());
            m.put("typeName", e.getValue());
            m.put("itemCount", n == null ? 0 : n);
            out.add(m);
        }
        return out;
    }

    @Override
    public List<Map<String, Object>> listItems(String paramType) {
        if (!ACTIVE_TYPES.containsKey(paramType)) {
            return List.of();
        }
        return jdbc.query(
                "select Param_Code as paramCode, `Value` as valueText, Param_Desc as paramDesc "
                        + "from systemparam where Param_Type = ? "
                        + "order by cast(Param_Code as signed), Param_Code",
                (rs, n) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("paramType", paramType);
                    m.put("paramCode", rs.getString("paramCode"));
                    m.put("value", rs.getString("valueText"));
                    m.put("paramDesc", rs.getString("paramDesc"));
                    return m;
                },
                paramType);
    }

    @Override
    public Map<String, String> options(String paramType) {
        Map<String, String> out = new LinkedHashMap<>();
        if (!ACTIVE_TYPES.containsKey(paramType)) {
            return out;
        }
        org.springframework.jdbc.core.RowCallbackHandler handler =
                rs -> out.put(rs.getString(1), rs.getString(2));
        jdbc.query(
                "select Param_Code, `Value` from systemparam where Param_Type = ? "
                        + "order by cast(Param_Code as signed), Param_Code",
                handler, paramType);
        return out;
    }

    @Override
    public int insert(String paramType, String paramCode, String value, String paramDesc) {
        requireActive(paramType);
        return jdbc.update(
                "insert into systemparam (Param_Type, Param_Code, `Value`, Param_Desc) values (?,?,?,?)",
                paramType, paramCode, value, paramDesc);
    }

    @Override
    public int update(String paramType, String oldCode, String newCode, String value, String paramDesc) {
        requireActive(paramType);

        if (paramDesc == null || paramDesc.isBlank()) {
            return jdbc.update(
                    "update systemparam set Param_Code = ?, `Value` = ? "
                            + "where Param_Type = ? and Param_Code = ?",
                    newCode, value, paramType, oldCode);
        }
        return jdbc.update(
                "update systemparam set Param_Code = ?, `Value` = ?, Param_Desc = ? "
                        + "where Param_Type = ? and Param_Code = ?",
                newCode, value, paramDesc, paramType, oldCode);
    }

    @Override
    public int delete(String paramType, String paramCode) {
        requireActive(paramType);
        return jdbc.update(
                "delete from systemparam where Param_Type = ? and Param_Code = ?", paramType, paramCode);
    }

    @Override
    public boolean exists(String paramType, String paramCode) {
        Integer n = jdbc.queryForObject(
                "select count(*) from systemparam where Param_Type = ? and Param_Code = ?",
                Integer.class, paramType, paramCode);
        return n != null && n > 0;
    }

    private static void requireActive(String paramType) {
        if (paramType == null || !ACTIVE_TYPES.containsKey(paramType)) {
            throw new IllegalArgumentException("非可管理的字典类型：" + paramType);
        }
    }

}
