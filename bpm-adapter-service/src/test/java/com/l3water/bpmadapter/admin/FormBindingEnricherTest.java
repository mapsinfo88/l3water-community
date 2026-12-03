package com.l3water.bpmadapter.admin;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.l3water.metadata.form.YamlFieldSchemaProvider;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormBindingEnricherTest {

    private final YamlFieldSchemaProvider provider = new YamlFieldSchemaProvider();

    private static Map<String, Object> row(String formType, String startUrl, String handleUrl) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nodeId", "UserTask30");
        m.put("nodeName", "现场处理");
        m.put("formType", formType);
        m.put("startFormUrl", startUrl);
        m.put("handleFormUrl", handleUrl);
        return m;
    }

    @Test
    @DisplayName("FORMTYPE 命中原生表单：renderer=schema，并带出标题与字段数")
    void 命中新表单() {
        Map<String, Object> out = FormBindingEnricher.enrich(
                row("work_leak_fill", null, null), provider);

        assertEquals("schema", out.get("renderer"));
        assertEquals(Boolean.TRUE, out.get("schemaAvailable"));
        assertEquals("测漏现场回填", out.get("schemaTitle"));
        assertEquals(8, out.get("schemaFieldCount"));
        assertTrue(FormBindingEnricher.prefersSchema(out));
    }

    @Test
    @DisplayName("FORMTYPE 查不到：回落 legacy，不假装有新表单")
    void 未命中回落legacy() {
        Map<String, Object> out = FormBindingEnricher.enrich(
                row("legacy_form_xyz", "/leak/go2LeakTask.mvc", null), provider);

        assertEquals("legacy", out.get("renderer"));
        assertEquals(Boolean.FALSE, out.get("schemaAvailable"));
        assertFalse(FormBindingEnricher.prefersSchema(out));
        assertNull(out.get("schemaTitle"), "回落时不应编造标题");
    }

    @Test
    @DisplayName("原有键一个不少，且保持顺序（前端按存在的键判断）")
    void 不改动原有键() {
        Map<String, Object> src = row("work_leak_fill", "/a.mvc", "/b.mvc");
        Map<String, Object> out = FormBindingEnricher.enrich(src, provider);

        assertEquals(new java.util.ArrayList<>(src.keySet()),
                new java.util.ArrayList<>(out.keySet()).subList(0, src.size()),
                "原有键必须原样保留在最前面");
        assertEquals(5, src.size(), "入参不应被修改");
        assertFalse(src.containsKey("renderer"), "enrich 不能就地改入参");
    }

    @Test
    @DisplayName("provider 缺失（裁剪部署）：一律 legacy，不抛异常")
    void 无元数据环境() {
        Map<String, Object> out = FormBindingEnricher.enrich(row("work_leak_fill", "/a.mvc", null), null);
        assertEquals("legacy", out.get("renderer"));
        assertEquals(Boolean.FALSE, out.get("schemaAvailable"));
    }

    @Test
    @DisplayName("FORMTYPE=-1（节点无表单）：即使 provider 有该键也不当成有表单")
    void 无表单标记() {
        Map<String, Object> out = FormBindingEnricher.enrich(row("-1", null, null), provider);
        assertEquals("legacy", out.get("renderer"));
        assertEquals(Boolean.FALSE, out.get("schemaAvailable"));
    }

    @Test
    @DisplayName("真库形态：FORMTYPE=1 时靠老 URL 映射解析（这是实际的连接方式）")
    void 靠URL映射解析() {
        var urlIndex = new com.l3water.metadata.form.LegacyFormUrlIndex(
                java.util.Map.of("/workEquip/go2Page1.mvc", "work_equip_fill"));

        Map<String, Object> out = FormBindingEnricher.enrich(
                row("1", "/workEquip/go2Page1.mvc", "/workEquip/go2Page1.mvc"), provider, urlIndex);

        assertEquals("schema", out.get("renderer"), "应通过 URL 命中新表单");
        assertEquals("legacyUrl", out.get("schemaMatchedBy"));
        assertEquals("work_equip_fill", out.get("schemaFormId"));
        assertEquals("设施维护回填", out.get("schemaTitle"));
    }

    @Test
    @DisplayName("真库形态：URL 没被映射时回落 legacy（默认状态，不会打开错表单）")
    void URL未映射回落() {
        var empty = new com.l3water.metadata.form.LegacyFormUrlIndex(java.util.Map.of());
        Map<String, Object> out = FormBindingEnricher.enrich(
                row("1", "/leak/go2LeakTask.mvc", null), provider, empty);

        assertEquals("legacy", out.get("renderer"));
        assertEquals(Boolean.FALSE, out.get("schemaAvailable"));
    }

    @Test
    @DisplayName("URL 带查询串也能匹配；最长前缀优先")
    void URL归一与最长前缀() {
        var idx = new com.l3water.metadata.form.LegacyFormUrlIndex(java.util.Map.of(
                "/workEquip/", "work_leak_fill",
                "/workEquip/go2Page1.mvc", "work_equip_fill"));

        assertEquals("work_equip_fill", idx.formIdOf("/workEquip/go2Page1.mvc?x=1"), "更具体的赢");
        assertEquals("work_leak_fill", idx.formIdOf("/workEquip/other.mvc"), "父级兜底");
    }
}
