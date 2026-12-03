package com.l3water.file.attachment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import com.l3water.file.config.FileAttachmentDbUrlPresentCondition;

@Component
@Conditional(FileAttachmentDbUrlPresentCondition.class)
public class JdbcAttachmentQuery implements AttachmentQueryPort {

    private static final RowMapper<Map<String, Object>> MAPPER = (rs, n) -> {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getInt("id"));
        m.put("objectid", rs.getInt("objectid"));
        m.put("layerName", rs.getString("layerName"));
        m.put("fname", rs.getString("fname"));
        m.put("types", rs.getString("types"));
        m.put("stortPath", rs.getString("stortPath"));
        m.put("extension", rs.getString("extension"));
        java.sql.Date d = rs.getDate("uploaddate");

        m.put("uploaddate", d == null ? null : Long.valueOf(d.getTime()));
        return m;
    };

    private final JdbcTemplate jdbc;

    public JdbcAttachmentQuery(@Qualifier("fileAttachmentJdbcTemplate") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public int insert(int objectid, String layerName, String fname, String types,
            String stortPath, String extension, java.sql.Date uploaddate) {
        return jdbc.update("insert into Attachment (objectid, layerName, fname, types, stortPath, extension, uploaddate)"
                + " values (?,?,?,?,?,?,?)",
                objectid, layerName, fname, types, stortPath, extension, uploaddate);
    }

    @Override
    public List<Map<String, Object>> selectByObjectidAndLayerName(int objectid, String layerName) {
        return jdbc.query("select id, objectid, layerName, fname, types, stortPath, extension, uploaddate"
                + " from Attachment where objectid = ? and layerName = ? order by id",
                MAPPER, objectid, layerName);
    }

    @Override
    public Optional<Map<String, Object>> findById(long id) {
        return jdbc.query("select id, objectid, layerName, fname, types, stortPath, extension, uploaddate"
                + " from Attachment where id = ?", MAPPER, id).stream().findFirst();
    }

    @Override
    public Optional<Map<String, Object>> findByPath(String stortPath) {
        return jdbc.query("select id, objectid, layerName, fname, types, stortPath, extension, uploaddate"
                + " from Attachment where stortPath = ? order by id limit 1", MAPPER, stortPath)
                .stream().findFirst();
    }

    @Override
    public int deleteById(long id) {
        return jdbc.update("delete from Attachment where id = ?", id);
    }
}
