package com.l3water.connector.mapping;

import com.l3water.connector.WorkListQuery;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RenamedSchemaMappingTest {

    private static SqlMapping mapping;

    @BeforeAll
    static void load() {
        mapping = YamlMappingLoader.loadFromClasspath("mappings/work-order-renamed.yaml");
    }

    @Test
    @DisplayName("列表：过滤列/排序列/主键全部用新列名")
    void 列表适配新列名() {
        var q = WorkListQuery.of(List.of("1", "2"), null, null, "abc", null, 1, 10);
        var compiled = WorkListSqlCompiler.listQuery(mapping, "probe_work", q);
        String sql = compiled.sql();

        assertTrue(sql.contains("l3_probe_work"), "表名应来自 domains：" + sql);
        assertTrue(sql.contains("status_code in ("), "过滤列应为新列名：" + sql);
        assertTrue(sql.contains("order by dispatched_at desc, task_id desc"), "排序应适配：" + sql);

        for (String legacy : List.of("Task_State", "Send_Time", "Leak_ID", "work_leak")) {
            assertFalse(sql.contains(legacy), "不应出现老列名 " + legacy + "：" + sql);
        }
    }

    @Test
    @DisplayName("详情：主键变量与别名兜底按映射走")
    void 详情适配() {
        var compiled = WorkListSqlCompiler.detailQuery(mapping, "probe_work", "P-1");
        String sql = compiled.sql();
        assertTrue(sql.contains("where task_id = ?"), "详情主键应为新列名：" + sql);
        assertTrue(sql.contains("as batch_num"), "缺列时用 NULL 兜出同名键：" + sql);
    }

    @Test
    @DisplayName("写语句：表名与主键来自 domains，列由调用方决定")
    void 写语句适配() {
        String upd = WriteSqlCompiler.updateSql(mapping, "l3_probe_work", "task_id",
                List.of("status_code"));
        assertEquals("update l3_probe_work set status_code = ? where task_id = ?", upd);

        String ins = WriteSqlCompiler.insertSql(mapping, "l3_probe_work",
                List.of("task_id", "status_code"));
        assertEquals("insert into l3_probe_work (task_id, status_code) values (?, ?)", ins);
    }

    @Test
    @DisplayName("同一份 Java：demo 映射与换名映射各自生成各自的 SQL")
    void 两份映射并存互不影响() {
        SqlMapping demo = YamlMappingLoader.loadFromClasspath("mappings/demo-work-order.yaml");
        var q = WorkListQuery.of(List.of("1"), null, null, null, null, 1, 10);

        String demoSql = WorkListSqlCompiler.listQuery(demo, "demo_leak", q).sql();
        String renamedSql = WorkListSqlCompiler.listQuery(mapping, "probe_work", q).sql();

        assertTrue(demoSql.contains("demo_work_leak") && demoSql.contains("Demo_State"), demoSql);
        assertTrue(renamedSql.contains("l3_probe_work") && renamedSql.contains("status_code"), renamedSql);
        assertFalse(demoSql.equals(renamedSql), "两份映射必然不同——这正是适配点");
    }

    @Test
    @DisplayName("映射里的域变量与写法：domains 段决定表名/主键/地址列")
    void 域变量来自映射() {
        Map<String, Map<String, String>> domains = mapping.domains();
        assertEquals("l3_probe_work", domains.get("probe_work").get("table"));
        assertEquals("task_id", domains.get("probe_work").get("pk"));
        assertEquals("addr", domains.get("probe_work").get("addr"));
    }
}
