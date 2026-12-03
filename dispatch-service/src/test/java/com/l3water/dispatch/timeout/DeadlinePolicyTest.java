package com.l3water.dispatch.timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.l3water.dispatch.work.WorkDomain;

class DeadlinePolicyTest {

    private final DeadlinePolicy policy = new DeadlinePolicy();
    private final Date base = Date.from(LocalDateTime.of(2026, 11, 19, 9, 0)
            .atZone(ZoneId.systemDefault()).toInstant());

    private Date plus(double hours) {
        return new Date(base.getTime() + Math.round(hours * 3600_000d));
    }

    private static Map<String, Object> form(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }

    @Test
    @DisplayName("抢修 6 小时：走 limit_hours，不受 Repair_LimitTime 只能填天的限制")
    void repairSixHours() {
        Date d = policy.compute(WorkDomain.REPAIR, form("limit_hours", "6"), base);
        assertNotNull(d);
        assertEquals(plus(6).getTime(), d.getTime());
    }

    @Test
    @DisplayName("抢修按原列 Repair_LimitTime（天）换算")
    void repairDays() {
        Date d = policy.compute(WorkDomain.REPAIR, form("repair_limittime", 1), base);
        assertEquals(plus(24).getTime(), d.getTime());
    }

    @Test
    @DisplayName("测漏按天、设施/跑水/定位按小时")
    void mixedUnits() {
        assertEquals(plus(48).getTime(),
                policy.compute(WorkDomain.LEAK, form("leak_limit_time", "2"), base).getTime());
        assertEquals(plus(8).getTime(),
                policy.compute(WorkDomain.EQUIP, form("repaired_limit", "8"), base).getTime());
        assertEquals(plus(3).getTime(),
                policy.compute(WorkDomain.ILL_RUN_WATER, form("limittime", "3"), base).getTime());
        assertEquals(plus(4).getTime(),
                policy.compute(WorkDomain.LOCATION, form("limit_hour", "4"), base).getTime());
    }

    @Test
    @DisplayName("停水单直接取 Plan_End_Time（datetime）")
    void waterSupplyUsesDatetime() {
        Date d = policy.compute(WorkDomain.WATER_SUPPLY,
                form("plan_end_time", "2026-11-19 18:30:00"), base);
        assertNotNull(d);
        assertEquals(LocalDateTime.of(2026, 11, 19, 18, 30)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), d.getTime());
    }

    @Test
    @DisplayName("显式 deadline 优先于任何时限列")
    void explicitDeadlineWins() {
        Date d = policy.compute(WorkDomain.REPAIR,
                form("deadline", "2026-11-20 12:00:00", "limit_hours", "6"), base);
        assertEquals(LocalDateTime.of(2026, 11, 20, 12, 0)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), d.getTime());
    }

    @Test
    @DisplayName("未设限（缺列/0/负数/非数字）返回 null —— 不参与超时判定，绝不瞎猜")
    void unsetLimitYieldsNull() {
        assertNull(policy.compute(WorkDomain.REPAIR, form(), base));
        assertNull(policy.compute(WorkDomain.REPAIR, form("repair_limittime", 0), base));
        assertNull(policy.compute(WorkDomain.EQUIP, form("repaired_limit", "-2"), base));
        assertNull(policy.compute(WorkDomain.LEAK, form("leak_limit_time", "abc"), base));
    }

    @Test
    @DisplayName("键名大小写不敏感（前端传 camelCase 也能命中）")
    void caseInsensitiveKeys() {
        Date d = policy.compute(WorkDomain.REPAIR, form("Limit_Hours", "6"), base);
        assertEquals(plus(6).getTime(), d.getTime());
    }
}
