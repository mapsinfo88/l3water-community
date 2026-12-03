package com.l3water.connector.mapping;

import com.l3water.connector.legacy.LegacyBpmTrace;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BpmTraceMappingTest {

    private static SqlMapping mapping;

    @BeforeAll
    static void load() {
        mapping = YamlMappingLoader.loadFromClasspath("mappings/bpm-trace.yaml");
    }

    private static String collapse(String s) {
        return s.replaceAll("\\s+", " ").trim();
    }

    @Test
    @DisplayName("五条模板齐全")
    void 模板齐全() {
        assertEquals(5, mapping.queries().size());
        for (String n : List.of("instance", "tasks", "activities", "currentActIds", "variables")) {
            assertTrue(mapping.queries().containsKey(n), "缺少模板 " + n);
        }

        assertTrue(mapping.projection().isEmpty());
    }

    @Test
    @DisplayName("五条模板与老实现逐字节等价")
    void 与老实现等价() {
        Map<String, String> expect = Map.of(
                "instance", LegacyBpmTrace.instance(),
                "tasks", LegacyBpmTrace.tasks(),
                "activities", LegacyBpmTrace.activities(),
                "currentActIds", LegacyBpmTrace.currentActIds(),
                "variables", LegacyBpmTrace.variables());

        for (Map.Entry<String, String> e : expect.entrySet()) {
            var compiled = NamedSqlCompiler.compile(mapping, e.getKey(), Map.of(), "PI-1");
            assertEquals(collapse(e.getValue()), collapse(compiled.sql()), e.getKey() + " 不等价");
            assertEquals(List.of("PI-1"), compiled.args());
        }
    }

    @Test
    @DisplayName("未知模板名直接报错并列出可用项")
    void 未知模板报错() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> NamedSqlCompiler.compile(mapping, "nope", Map.of()));
        assertTrue(e.getMessage().contains("nope"));
        assertTrue(e.getMessage().contains("tasks"), "报错应列出可用模板名");
    }

    @Test
    @DisplayName("轨迹查询是只读的：不含任何写动词")
    void 只读() {
        for (String sql : mapping.queries().values()) {
            String s = sql.toLowerCase();
            assertTrue(!s.contains("insert ") && !s.contains("update ") && !s.contains("delete "),
                    "轨迹模板不应包含写操作：" + sql);
        }
    }
}
