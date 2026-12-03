package com.l3water.connector.mapping;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkWriteMappingTest {

    private static SqlMapping mapping;

    @BeforeAll
    static void load() {
        mapping = YamlMappingLoader.loadFromClasspath("mappings/demo-work-order.yaml");
    }

    private static final Map<String, String[]> DOMAINS = Map.of(
            "demo_leak", new String[] {"Demo_Leak_ID"},
            "demo_equip", new String[] {"Demo_Form_ID"},
            "demo_repair", new String[] {"Demo_Repair_ID"},
            "demo_water", new String[] {"Demo_Water_ID"},
            "demo_locate", new String[] {"Demo_Loc_ID"},
            "demo_supply", new String[] {"Demo_Supply_ID"});

    @Test
    @DisplayName("六域 × 单列/多列：update 骨架拼装正确")
    void update拼装() {
        List<List<String>> columnSets = List.of(
                List.of("demo_state"),
                List.of("demo_state", "demo_finish_time"),
                List.of("demo_state", "demo_finish_time", "demo_batch"),
                List.of("demo_image"));

        for (Map.Entry<String, String[]> e : DOMAINS.entrySet()) {
            String table = e.getKey();
            String pk = e.getValue()[0];
            for (List<String> cols : columnSets) {
                String actual = WriteSqlCompiler.updateSql(mapping, table, pk, cols);
                String expected = "update " + table + " set "
                        + String.join(", ", cols.stream().map(c -> c + " = ?").toList())
                        + " where " + pk + " = ?";
                assertEquals(expected, actual, table + " cols=" + cols);
            }
        }
    }

    @Test
    @DisplayName("没有可写列：不发语句（不能生成 `set  where`）")
    void 无列不发语句() {
        assertNull(WriteSqlCompiler.updateSql(mapping, "demo_leak", "Demo_Leak_ID", List.of()));
        assertNull(WriteSqlCompiler.updateSql(mapping, "demo_leak", "Demo_Leak_ID", null));
    }

    @Test
    @DisplayName("参数占位符数量 = 列数 + 1（主键在最后）")
    void 占位符数量() {
        String sql = WriteSqlCompiler.updateSql(mapping, "demo_leak", "Demo_Leak_ID",
                List.of("demo_state", "demo_finish_time"));
        long q = sql.chars().filter(c -> c == '?').count();
        assertEquals(3, q, "实际 SQL: " + sql);
        assertTrue(sql.endsWith("where Demo_Leak_ID = ?"), "主键必须在最后： " + sql);
    }

    @Test
    @DisplayName("insert：六域 × 多列拼装正确")
    void insert拼装() {
        List<List<String>> columnSets = List.of(
                List.of("demo_state"),
                List.of("demo_state", "demo_event_ref", "demo_operator"),
                List.of("Demo_Leak_ID", "demo_state", "demo_batch"));

        for (String table : DOMAINS.keySet()) {
            for (List<String> cols : columnSets) {
                String actual = WriteSqlCompiler.insertSql(mapping, table, cols);
                String expected = "insert into " + table + " ("
                        + String.join(", ", cols) + ") values ("
                        + "?, ".repeat(cols.size() - 1) + "?)";
                assertEquals(expected, actual, table + " cols=" + cols);
            }
        }
    }

    @Test
    @DisplayName("insert：占位符数量 = 列数")
    void insert占位符数量() {
        String sql = WriteSqlCompiler.insertSql(mapping, "demo_leak",
                List.of("Demo_Leak_ID", "demo_state"));
        long q = sql.chars().filter(c -> c == '?').count();
        assertEquals(2, q, "实际 SQL: " + sql);
        assertEquals("insert into demo_leak (Demo_Leak_ID, demo_state) values (?, ?)", sql);
    }

    @Test
    @DisplayName("insert：空列集不发语句（必然失败的 SQL 挡在生成阶段）")
    void insert空列不发语句() {

        assertNull(WriteSqlCompiler.insertSql(mapping, "demo_leak", List.of()));
        assertNull(WriteSqlCompiler.insertSql(mapping, "demo_leak", null));
    }

    @Test
    @DisplayName("模板变量全部替换，不留 ${...}")
    void 变量替换干净() {
        String sql = WriteSqlCompiler.updateSql(mapping, "demo_equip", "Demo_Form_ID",
                List.of("demo_state"));
        assertEquals("update demo_equip set demo_state = ? where Demo_Form_ID = ?", sql);
    }

    @Test
    @DisplayName("映射缺 writes.update 时明确报错，而不是发一条坏 SQL")
    void 缺模板报错() {
        var withoutWrites = YamlMappingLoader.loadFromClasspath("mappings/bpm-trace.yaml");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> WriteSqlCompiler.updateSql(withoutWrites, "t", "id", List.of("c")));
        assertTrue(e.getMessage().contains("writes.update"));
    }
}
