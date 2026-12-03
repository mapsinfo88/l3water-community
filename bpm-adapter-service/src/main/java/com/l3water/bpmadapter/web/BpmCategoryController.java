package com.l3water.bpmadapter.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/bpm/design/categories")
public class BpmCategoryController {

    private final JdbcTemplate jdbc;

    public BpmCategoryController(@Qualifier("bpmJdbcTemplate") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> list() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select t.TYPEID typeId, t.PTYPEID parentId, t.TYPENAME typeName,"
                        + " t.DESCRIPTION description,"
                        + " (select count(*) from bpm_definition d where d.TYPEID = t.TYPEID) definitionCount"
                        + " from bpm_def_type t order by t.PTYPEID, t.TYPENAME");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", rows);
        return CodeEnvelope.success(data).toMap();
    }

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> create(@RequestBody(required = false) Map<String, Object> body) {
        try {
            String typeName = requiredName(body);
            String parentId = parentId(body, "-1");
            String description = description(body);
            requireParentExists(parentId);
            requireUniqueName(parentId, typeName, null);

            String typeId = UUID.randomUUID().toString();
            jdbc.update("insert into bpm_def_type (TYPEID, PTYPEID, TYPENAME, DESCRIPTION)"
                    + " values (?,?,?,?)", typeId, parentId, typeName, description);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("typeId", typeId);
            return CodeEnvelope.success(data).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @PostMapping(value = "/{typeId}/update", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> update(@PathVariable String typeId,
                                      @RequestBody(required = false) Map<String, Object> body) {
        try {
            requireExists(typeId);
            String typeName = requiredName(body);
            String parentId = parentId(body, "-1");
            String description = description(body);
            if (typeId.equals(parentId)) {
                throw new IllegalArgumentException("上级分类不能是自己");
            }
            requireParentExists(parentId);
            requireNotDescendant(typeId, parentId);
            requireUniqueName(parentId, typeName, typeId);

            jdbc.update("update bpm_def_type set PTYPEID = ?, TYPENAME = ?, DESCRIPTION = ?"
                    + " where TYPEID = ?", parentId, typeName, description, typeId);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("typeId", typeId);
            return CodeEnvelope.success(data).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @PostMapping(value = "/{typeId}/delete", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> delete(@PathVariable String typeId) {
        try {
            requireExists(typeId);
            Integer children = jdbc.queryForObject(
                    "select count(*) from bpm_def_type where PTYPEID = ?", Integer.class, typeId);
            if (children != null && children > 0) {
                throw new IllegalArgumentException("该分类下还有 " + children + " 个子分类，不能删除");
            }
            Integer used = jdbc.queryForObject(
                    "select count(*) from bpm_definition where TYPEID = ?", Integer.class, typeId);
            if (used != null && used > 0) {
                throw new IllegalArgumentException("该分类下还有 " + used + " 个流程定义，不能删除");
            }
            jdbc.update("delete from bpm_def_type where TYPEID = ?", typeId);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("typeId", typeId);
            data.put("deleted", true);
            return CodeEnvelope.success(data).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    private static String requiredName(Map<String, Object> body) {
        String name = trimToNull(body == null ? null : body.get("typeName"));
        if (name == null) {
            throw new IllegalArgumentException("分类名称不能为空");
        }
        if (name.length() > 100) {
            throw new IllegalArgumentException("分类名称最多 100 个字符（库列 TYPENAME varchar(100)）");
        }
        return name;
    }

    private static String parentId(Map<String, Object> body, String fallback) {
        String id = trimToNull(body == null ? null : body.get("parentId"));
        return id == null ? fallback : id;
    }

    private static String description(Map<String, Object> body) {
        String text = trimToNull(body == null ? null : body.get("description"));
        if (text != null && text.length() > 1000) {
            throw new IllegalArgumentException("描述最多 1000 个字符（库列 DESCRIPTION varchar(1000)）");
        }
        return text;
    }

    private void requireExists(String typeId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from bpm_def_type where TYPEID = ?", Integer.class, typeId);
        if (n == null || n == 0) {
            throw new IllegalArgumentException("分类不存在：" + typeId);
        }
    }

    private void requireParentExists(String parentId) {
        if ("-1".equals(parentId)) {
            return;
        }
        requireExists(parentId);
    }

    private void requireUniqueName(String parentId, String typeName, String excludeTypeId) {
        List<Object> args = new ArrayList<>();
        args.add(parentId);
        args.add(typeName);
        String sql = "select count(*) from bpm_def_type where PTYPEID = ? and TYPENAME = ?";
        if (excludeTypeId != null) {
            sql += " and TYPEID <> ?";
            args.add(excludeTypeId);
        }
        Integer n = jdbc.queryForObject(sql, Integer.class, args.toArray());
        if (n != null && n > 0) {
            throw new IllegalArgumentException("同级下已存在同名分类：" + typeName);
        }
    }

    private void requireNotDescendant(String typeId, String parentId) {
        String cursor = parentId;
        for (int depth = 0; depth < 50; depth++) {
            if ("-1".equals(cursor) || cursor == null || cursor.isBlank()) {
                return;
            }
            if (typeId.equals(cursor)) {
                throw new IllegalArgumentException("上级分类不能是自己的下级");
            }
            List<String> next = jdbc.query(
                    "select PTYPEID from bpm_def_type where TYPEID = ?",
                    (rs, i) -> rs.getString(1), cursor);
            cursor = next.isEmpty() ? null : next.get(0);
        }
        throw new IllegalArgumentException("分类层级过深，疑似存在环");
    }

    private static String trimToNull(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }
}
