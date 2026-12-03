package com.l3water.connector.mapping;

import com.l3water.connector.WorkListQuery;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkOrderMappingTest {

    private record Domain(String key, String table, String pk, String addr,
                          String pkKey, String addrKey, String limitKey) {
    }

    private static final List<Domain> DOMAINS = List.of(
            new Domain("demo_leak", "demo_work_leak", "Demo_Leak_ID", "Demo_Addr",
                    "Leak_ID", "Leak_addr", "Leak_Limit_Time"),
            new Domain("demo_equip", "demo_work_equip", "Demo_Form_ID", "Demo_Addr",
                    "RepairForm_ID", "Addr", "Repaired_Limit"),
            new Domain("demo_repair", "demo_work_repair", "Demo_Repair_ID", "Demo_Addr",
                    "Repair_ID", "Addr", "Repair_LimitTime"),
            new Domain("demo_water", "demo_work_water", "Demo_Water_ID", "Demo_Addr",
                    "RiunWateForm_ID", "Addr", "LimitTime"),
            new Domain("demo_locate", "demo_work_locate", "Demo_Loc_ID", "Demo_Loc_Addr",
                    "Location_ID", "Location_Addr", "Limit_Hour"),
            new Domain("demo_supply", "demo_work_supply", "Demo_Supply_ID", "Demo_Addr",
                    "CutWater_ID", "Addr", "Plan_End_Time"));

    private static SqlMapping mapping;

    @BeforeAll
    static void load() {
        mapping = YamlMappingLoader.loadFromClasspath("mappings/demo-work-order.yaml");
    }

    @Test
    @DisplayName("六域全部声明，且与设计稿一致")
    void 六域声明与设计稿一致() {
        assertEquals(6, mapping.domains().size(), "应声明 6 个域");
        for (Domain d : DOMAINS) {
            var vars = mapping.domains().get(d.key());
            assertTrue(vars != null, "缺少域 " + d.key());
            assertEquals(d.table(), vars.get("table"), d.key() + " 表名不一致");
            assertEquals(d.pk(), vars.get("pk"), d.key() + " 主键不一致");
            assertEquals(d.addr(), vars.get("addr"), d.key() + " 地址列不一致");
            assertEquals(d.pkKey(), vars.get("pkKey"), d.key() + " 契约主键键名不一致");
            assertEquals(d.addrKey(), vars.get("addrKey"), d.key() + " 契约地址键名不一致");
            assertEquals(d.limitKey(), vars.get("limitKey"), d.key() + " 契约限时键名不一致");
        }
    }

    @Test
    @DisplayName("保留 select t.*：固定列会改变响应键集合")
    void 保留通配投影() {
        var first = mapping.projection().get(0);
        assertEquals("t.*", first.column());
        assertEquals(null, first.alias(), "通配投影不应加别名");
        assertEquals(1, mapping.projection().stream()
                .filter(p -> "t.*".equals(p.column())).count(), "通配只需一次，多写等于重复列");
    }

    @Test
    @DisplayName("六域列表 SQL 各自出齐契约七键，且不留未替换的占位符")
    void 契约别名六域齐全() {
        for (Domain d : DOMAINS) {
            String sql = WorkListSqlCompiler.listQuery(mapping, d.key(), empty()).sql();
            assertTrue(!sql.contains("${"), d.key() + " 编译后不应留占位符：" + sql);

            for (String key : List.of(d.pkKey(), "Code", "Task_State", "Send_Time",
                    d.addrKey(), "OperatorName", d.limitKey())) {
                assertTrue(sql.contains(" " + key) || sql.contains(" as " + key),
                        d.key() + " 缺响应键 " + key + "：" + sql);
            }

            assertTrue(sql.contains("NULL " + d.limitKey()),
                    d.key() + " 的限时列应 NULL 兜底：" + sql);

            assertTrue(sql.contains(d.pk() + " " + d.pkKey()), d.key() + " 别名应指向真列：" + sql);
        }
    }

    @Test
    @DisplayName("未知域直接报错并列出可用域")
    void 未知域报错() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> WorkListSqlCompiler.listQuery(mapping, "demo_nope", empty()));
        assertTrue(e.getMessage().contains("demo_nope"));
        assertTrue(e.getMessage().contains("demo_leak"), "报错应列出可用域");
    }

    @Test
    @DisplayName("非法状态值按没传处理，不报错")
    void 非法状态被丢弃() {
        WorkListQuery q = WorkListQuery.of(List.of("1", "9", "abc"), null, null, null, null, 1, 20);
        assertEquals(Set.of("1"), q.taskStatuses());
        var compiled = WorkListSqlCompiler.listQuery(mapping, DOMAINS.get(0).key(), q);
        assertTrue(compiled.sql().contains("Demo_State in (?)"), () -> compiled.sql());
    }

    @Test
    @DisplayName("空状态集合不生成 in ()")
    void 空集合不生成in() {
        WorkListQuery q = WorkListQuery.of(List.of("9"), null, null, null, null, 1, 20);
        String sql = WorkListSqlCompiler.listQuery(mapping, "demo_leak", q).sql();

        assertTrue(!sql.contains("Demo_State in"), "无合法状态时不应出现状态过滤：" + sql);
        assertTrue(!sql.contains("in ()"), () -> sql);
    }

    @Test
    @DisplayName("时间格式：接受两种口径，其余在编译期报错")
    void 时间口径() {

        var ok1 = WorkListSqlCompiler.listQuery(mapping, "demo_leak",
                WorkListQuery.of(null, "2026-11-01", "2026-11-30 23:59:59", null, null, 1, 20));
        assertEquals(4, ok1.args().size(), "起止两参 + 分页两参：" + ok1.args());
        assertTrue(ok1.args().get(0).toString().startsWith("2026-11-01"), () -> ok1.args().toString());
        assertTrue(ok1.args().get(1).toString().startsWith("2026-11-30"), () -> ok1.args().toString());

        WorkListQuery bad = WorkListQuery.of(null, "2026/11/01", null, null, null, 1, 20);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> WorkListSqlCompiler.listQuery(mapping, "demo_leak", bad));
        assertTrue(e.getMessage().contains("时间格式转换发生异常"));
    }

    @Test
    @DisplayName("关键词三路匹配：主键 / 地址列 / 单号（地址列来自 domains）")
    void 关键词三路匹配() {
        var compiled = WorkListSqlCompiler.listQuery(mapping, "demo_locate",
                WorkListQuery.of(null, null, null, "abc", null, 1, 20));

        assertTrue(compiled.sql().contains("Demo_Loc_ID like ?"), () -> compiled.sql());
        assertTrue(compiled.sql().contains("Demo_Loc_Addr like ?"), () -> compiled.sql());
        assertTrue(compiled.sql().contains("Demo_Code like ?"), () -> compiled.sql());
        assertEquals(3, compiled.args().stream().filter(a -> a.equals("%abc%")).count(),
                "三处关键词绑定同值：" + compiled.args());
    }

    @Test
    @DisplayName("详情查询：无 1=1、多一列 demo 批次号，键集合六域一致")
    void 详情带批次号列() {
        for (Domain d : DOMAINS) {
            var compiled = WorkListSqlCompiler.detailQuery(mapping, d.key(), "ID-001");
            assertTrue(compiled.sql().contains("t.Demo_Batch as batch_num"),
                    d.key() + " 详情应补 demo 批次列：" + compiled.sql());

            assertTrue(compiled.sql().contains("t.Demo_Finish_Time as Finish_Time"),
                    d.key() + " 详情应补完成时间：" + compiled.sql());
            assertTrue(compiled.sql().contains("NULL as Process_ID"),
                    d.key() + " 详情应兜住流程实例号这个键：" + compiled.sql());
            assertTrue(!compiled.sql().contains("${"), d.key() + " 详情不应留占位符");
            assertTrue(!compiled.sql().contains("where 1=1"), d.key() + " 详情不应带 1=1");
            assertTrue(compiled.sql().contains(d.pk() + " = ?"), d.key() + " 详情按主键等值");
        }
    }

    private static WorkListQuery empty() {
        return WorkListQuery.of(null, null, null, null, null, 1, 20);
    }
}
