package com.l3water.metadata.form;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormSchemaProviderTest {

    private static FieldSchemaProvider provider;

    @BeforeAll
    static void load() {
        provider = new YamlFieldSchemaProvider();
    }

    @Test
    @DisplayName("12 张表单全部加载，共 95 个字段")
    void 全量加载() {
        assertEquals(12, provider.formIds().size(), "与移动端 FormSchema.kt 的表单数一致");
        int total = provider.all().stream().mapToInt(f -> f.fields().size()).sum();
        assertEquals(95, total, "与生成器统计一致；数字变了说明源端改过，需重新生成");
    }

    @Test
    @DisplayName("formId 与移动端、BPM FORMTYPE 同一套取值")
    void formId集合() {
        assertTrue(provider.formIds().containsAll(List.of(
                "work_repair", "task_complete", "work_equip_fill", "work_leak_fill",
                "work_illrunwater_fill", "routing_task_fill", "plan_progress")));
    }

    @Test
    @DisplayName("代表性表单逐字段核对（类型、必填、选项、数量上限）")
    void 代表性字段() {
        FormSchema repair = provider.get("work_repair");
        assertNotNull(repair);
        assertEquals("抢修处理", repair.title());
        assertEquals(6, repair.fields().size());

        FormField remark = field(repair, "remark");
        assertEquals(FieldType.TEXT, remark.type());
        assertTrue(remark.required());
        assertEquals(Boolean.TRUE, remark.multiline());
        assertEquals(500, remark.maxLength());

        FormField material = field(repair, "pipeMaterial");
        assertEquals(FieldType.SELECT, material.type());
        assertEquals(4, material.options().size(), "内联 listOf 选项必须被解析出来");
        assertEquals("CI", material.options().get(0).value());

        FormField photos = field(repair, "photos");
        assertEquals(FieldType.PHOTO, photos.type());
        assertEquals(1, photos.minCount());
        assertEquals(6, photos.maxCount());

        FormField location = field(repair, "location");
        assertEquals(FieldType.LOCATION, location.type());
    }

    @Test
    @DisplayName("数值型：unit / min / max 原样保留")
    void 数值字段() {
        FormField diameter = field(provider.get("work_repair"), "pipeDiameter");
        assertEquals(FieldType.NUMBER, diameter.type());
        assertEquals("mm", diameter.unit());
        assertEquals(15.0, diameter.min());
        assertEquals(2000.0, diameter.max());
    }

    @Test
    @DisplayName("多选：选项来自命名常量")
    void 多选字段() {
        FormField equipType = field(provider.get("work_equip_fill"), "equipType");
        assertEquals(FieldType.MULTI_SELECT, equipType.type());
        assertEquals(6, equipType.options().size(), "EQUIP_TYPE_OPTIONS 有 6 项");
    }

    @Test
    @DisplayName("未知 formId 返回 null（由调用方决定 404 还是降级）")
    void 未知表单() {
        assertNull(provider.get("nope"));
        assertNull(provider.get(null));
    }

    @Test
    @DisplayName("下发结构：键顺序稳定，未配置的属性不出现")
    void 下发结构() {
        Map<String, Object> m = provider.get("work_repair").toMap();
        assertEquals(List.of("formId", "title", "fields"), List.copyOf(m.keySet()));

        @SuppressWarnings("unchecked")
        Map<String, Object> remark = (Map<String, Object>) ((List<?>) m.get("fields")).get(0);
        assertEquals(List.of("key", "type", "label", "required", "multiline", "maxLength"),
                List.copyOf(remark.keySet()),
                "没配的属性不要出现 null 键，否则前端区分不了「没配」和「配成空」");
    }

    @Test
    @DisplayName("字段 key 非法时构造即失败（避免写库时静默丢弃）")
    void key校验() {
        assertThrows(IllegalArgumentException.class, () -> new FormField(
                "bad-key", "标签", FieldType.TEXT, false, null, null, null,
                null, null, null, null, null, null, null, List.of()));
    }

    @Test
    @DisplayName("同一表单重复 key 直接报错（回填时后一个会覆盖前一个）")
    void 重复key() {
        FormField a = new FormField("dup", "A", FieldType.TEXT, false, null, null, null,
                null, null, null, null, null, null, null, List.of());
        FormField b = new FormField("dup", "B", FieldType.TEXT, false, null, null, null,
                null, null, null, null, null, null, null, List.of());
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new FormSchema("x", "X", List.of(a, b)));
        assertTrue(e.getMessage().contains("dup"));
    }

    private static FormField field(FormSchema s, String key) {
        return s.fields().stream().filter(f -> f.key().equals(key)).findFirst()
                .orElseThrow(() -> new AssertionError("表单 " + s.formId() + " 缺字段 " + key));
    }
}
