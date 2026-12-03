package com.l3water.dispatch.work;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WorkDomainMappingKeyTest {

    @Test
    @DisplayName("demo 映射：六域全部解析到 demo_* 键")
    void demo映射键() {

        Set<String> demoKeys = Set.of(
                "demo_leak", "demo_equip", "demo_repair", "demo_water", "demo_locate", "demo_supply");

        assertEquals("demo_leak", WorkDomain.LEAK.resolveMappingKey(demoKeys));
        assertEquals("demo_equip", WorkDomain.EQUIP.resolveMappingKey(demoKeys));
        assertEquals("demo_repair", WorkDomain.REPAIR.resolveMappingKey(demoKeys));
        assertEquals("demo_water", WorkDomain.ILL_RUN_WATER.resolveMappingKey(demoKeys));
        assertEquals("demo_locate", WorkDomain.LOCATION.resolveMappingKey(demoKeys));
        assertEquals("demo_supply", WorkDomain.WATER_SUPPLY.resolveMappingKey(demoKeys));
    }

    @Test
    @DisplayName("真实映射：没有 demo 键时回退表名")
    void 真实映射键回退表名() {
        Set<String> realKeys = Set.of(
                "work_leak", "work_equip", "work_repair", "work_illrunwater", "work_location", "work_watersupply");

        assertEquals("work_leak", WorkDomain.LEAK.resolveMappingKey(realKeys));
        assertEquals("work_illrunwater", WorkDomain.ILL_RUN_WATER.resolveMappingKey(realKeys));
    }

    @Test
    @DisplayName("映射键完全对不上：返回表名，交由下游报未知域（不静默用错域）")
    void 键缺失返回表名() {
        Set<String> empty = Set.of();
        assertEquals("work_leak", WorkDomain.LEAK.resolveMappingKey(empty));
    }

    @Test
    @DisplayName("demo 键一律用 demo_ 前缀（不与真实表名词形冲突）")
    void demo键统一前缀() {
        for (WorkDomain d : WorkDomain.values()) {
            org.junit.jupiter.api.Assertions.assertTrue(d.demoKey.startsWith("demo_"),
                    d.name() + " 的 demoKey 应以 demo_ 开头：" + d.demoKey);
        }
    }
}
