package com.l3water.connector.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DemoMappingsTest {

    private static SqlMapping load(String path) {
        SqlMapping m = YamlMappingLoader.loadFromClasspath(path);
        assertNotNull(m, path + " 应能加载");
        return m;
    }

    private static final Pattern SYNTHETIC_SOURCE = Pattern.compile(
            "^(?:t\\.\\*|NULL|t\\.Demo_\\w+|t\\.\\$\\{(?:pk|addr)\\})$");

    @Test
    @DisplayName("demo-event：可加载且静态校验无 ERROR")
    void demoEvent可用() {
        SqlMapping m = load("mappings/demo-event.yaml");
        assertEquals("demo-event", m.id());
        assertEquals("demo_event", m.source().table());
        assertEquals("Demo_ID", m.source().idColumn());
        assertEquals(17, m.projection().size());
        assertEquals(1, m.derived().size());
        assertEquals(4, m.filters().size());

        assertEquals(4, m.orderBy().size());

        MappingValidator.Report r = MappingValidator.validate(m);
        assertFalse(r.hasErrors(), () -> "校验应无 ERROR：" + r.issues());
    }

    @Test
    @DisplayName("demo-work-order：六域 + 写骨架 + 详情，可加载且无 ERROR")
    void demoWorkOrder可用() {
        SqlMapping m = load("mappings/demo-work-order.yaml");
        assertEquals("demo-work-order", m.id());
        assertEquals(6, m.domains().size());

        assertEquals("update ${table} set ${assignments} where ${pk} = ?", m.writes().get("update"));
        assertTrue(m.writes().containsKey("insert"));
        assertTrue(m.writes().containsKey("attachmentInsert"), "周边表清单应包含附件表");
        assertTrue(m.writes().containsKey("eventSendWithType"), "事件回写（带类型）应在清单");
        assertTrue(m.writes().containsKey("cutWaterReasonInsert"), "停水原因子表应在清单");

        assertEquals("Demo_Form_ID", m.domains().get("demo_equip").get("pk"));

        assertNotNull(m.detail());

        assertEquals(3, m.detail().extraProjection().size());
        assertEquals("${pk} = ?", m.detail().where());

        MappingValidator.Report r = MappingValidator.validate(m);
        assertFalse(r.hasErrors(), () -> "校验应无 ERROR：" + r.issues());
    }

    @Test
    @DisplayName("demo 映射可编译出五类预览（引擎能力自证，占位符与参数自动核对）")
    void demo映射可预览() {
        SqlMapping event = load("mappings/demo-event.yaml");
        SqlMapping work = load("mappings/demo-work-order.yaml");

        MappingPreview.Result list = MappingPreview.list(event,
                MappingPreview.eventQuery(null, null, null, 0, 10));
        assertTrue(list.sql().startsWith("select"), () -> list.sql());
        assertTrue(list.warnings().isEmpty(), () -> String.join("; ", list.warnings()));

        MappingPreview.Result count = MappingPreview.count(event,
                MappingPreview.eventQuery(null, null, null, null, null));
        assertTrue(count.sql().contains("count(1)"), () -> count.sql());
        assertTrue(count.sql().contains("demo_event"), () -> count.sql());

        MappingPreview.Result wl = MappingPreview.workList(work, "demo_leak",
                MappingPreview.workListQuery(null, null, null, null, null, 1, 10));
        assertTrue(wl.sql().contains("demo_work_leak"), () -> wl.sql());
        assertTrue(wl.sql().contains("Demo_Leak_ID"), () -> wl.sql());
        assertTrue(wl.warnings().isEmpty(), () -> String.join("; ", wl.warnings()));

        MappingPreview.Result wc = MappingPreview.workCount(work, "demo_leak",
                MappingPreview.workListQuery(null, null, null, null, null, null, null));
        assertTrue(wc.sql().contains("count(*)"), () -> wc.sql());

        MappingPreview.Result detail = MappingPreview.detail(work, "demo_leak", "D0001");
        assertTrue(detail.sql().contains("Demo_Batch"), () -> detail.sql());
        assertTrue(detail.args().contains("D0001"), () -> detail.args().toString());
        assertTrue(detail.warnings().isEmpty(), () -> String.join("; ", detail.warnings()));
    }

    @Test
    @DisplayName("demo 映射不携带真实客户库结构（黑名单抽查 + 来源侧逐列核对）")
    void demo不含真实结构() {

        List<String> yamlTexts = List.of(
                load("mappings/demo-event.yaml").toString(),
                load("mappings/demo-work-order.yaml").toString());
        for (String t : yamlTexts) {
            assertFalse(hasWord(t, "Event_ID"), "不应出现真实列名 Event_ID");
            assertFalse(hasWord(t, "work_leak"), "不应出现真实表名 work_leak");
            assertFalse(hasWord(t, "event_report_ref"), "不应出现真实表名 event_report_ref");
            assertFalse(hasWord(t, "sjspipe"), "不应出现真实数据源名 sjspipe");
        }
        assertWorkOrderSourceSideSynthetic();
    }

    private static void assertWorkOrderSourceSideSynthetic() {
        SqlMapping m = load("mappings/demo-work-order.yaml");
        List<SqlMapping.Projection> sourceSide = new ArrayList<>(m.projection());
        sourceSide.addAll(m.detail().extraProjection());
        for (SqlMapping.Projection p : sourceSide) {
            assertTrue(SYNTHETIC_SOURCE.matcher(p.column()).matches(),
                    "来源列必须是虚构结构（demo_* 表的 Demo_ 列 / t.* / NULL 兜底），实际：" + p.column());
        }
        for (Map.Entry<String, Map<String, String>> e : m.domains().entrySet()) {
            Map<String, String> vars = e.getValue();
            assertTrue(vars.get("table").startsWith("demo_"), e.getKey() + " 表名必须虚构");
            assertTrue(vars.get("pk").startsWith("Demo_"), e.getKey() + " 主键列必须虚构");
            assertTrue(vars.get("addr").startsWith("Demo_"), e.getKey() + " 地址列必须虚构");
            assertFalse(vars.get("pkKey").startsWith("Demo_"),
                    e.getKey() + " 的主键键名应是对外的契约列名，不是库里那列");
        }
    }

    private static boolean hasWord(String text, String word) {
        return java.util.regex.Pattern.compile("\\b" + java.util.regex.Pattern.quote(word) + "\\b")
                .matcher(text).find();
    }
}
