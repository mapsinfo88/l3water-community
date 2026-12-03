package com.l3water.gis.layer;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Conditional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.l3water.gis.config.GisDbUrlPresentCondition;

@Component
@Conditional(GisDbUrlPresentCondition.class)
public class JdbcValvePlan implements ValvePlanPort {

    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String COLUMNS =
            "`NAME`, KIND, EDGE_ID, SOURCE_NODE_ID, DATE_FORMAT(CREATED_AT, '%Y-%m-%d %H:%i:%s') as CREATED_AT, CREATED_BY";

    private static final RowMapper<Summary> SUMMARY_MAPPER = (rs, n) ->
            new Summary(
                    rs.getString("NAME"),
                    rs.getString("KIND"),
                    rs.getString("EDGE_ID"),
                    rs.getString("SOURCE_NODE_ID"),
                    rs.getString("CREATED_AT"),
                    rs.getString("CREATED_BY"));

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    @Autowired
    public JdbcValvePlan(JdbcTemplate gisJdbcTemplate, ObjectMapper objectMapper) {
        this.jdbc = gisJdbcTemplate;
        this.json = objectMapper;
    }

    @Override
    public List<Summary> list() {
        return jdbc.query(
                "select " + COLUMNS + " from gis_valve_plan order by CREATED_AT desc, `NAME` asc",
                SUMMARY_MAPPER);
    }

    @Override
    public Plan findByName(String name) {
        List<Plan> rows = jdbc.query(
                "select " + COLUMNS + ", FEATURES from gis_valve_plan where `NAME` = ?",
                (rs, n) -> new Plan(
                        rs.getString("NAME"),
                        rs.getString("KIND"),
                        rs.getString("EDGE_ID"),
                        rs.getString("SOURCE_NODE_ID"),
                        rs.getString("CREATED_AT"),
                        rs.getString("CREATED_BY"),
                        read(rs.getString("FEATURES"))),
                name);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public boolean insert(Plan plan) {
        try {
            jdbc.update(
                    "insert into gis_valve_plan"
                            + " (`NAME`, KIND, EDGE_ID, SOURCE_NODE_ID, FEATURES, CREATED_AT, CREATED_BY)"
                            + " values (?,?,?,?,?,?,?)",
                    plan.name(),
                    plan.kind(),
                    plan.edgeId(),
                    plan.sourceNodeId(),
                    write(plan.features()),
                    Timestamp.valueOf(LocalDateTime.parse(plan.createdAt(), DISPLAY)),
                    plan.createdBy());
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    @Override
    public boolean delete(String name) {
        return jdbc.update("delete from gis_valve_plan where `NAME` = ?", name) > 0;
    }

    private String write(Map<String, Object> features) {
        try {
            return json.writeValueAsString(features);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("预案内容无法序列化为 JSON", e);
        }
    }

    private Map<String, Object> read(String features) {
        try {
            return json.readValue(features, new TypeReference<LinkedHashMap<String, Object>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("库里的预案内容不是合法 JSON 对象", e);
        }
    }
}
