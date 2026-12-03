package com.l3water.monitor.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.l3water.monitor.query.MonitorQueryPort;
import com.l3water.monitor.service.MonitorAggregateService;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class MonitorControllerDeviceParaTest {

    private final AtomicReference<Object[]> forwarded = new AtomicReference<>();

    private MonitorController controllerReturning(List<Map<String, Object>> rows) {
        MonitorQueryPort stub = (MonitorQueryPort) Proxy.newProxyInstance(
                MonitorQueryPort.class.getClassLoader(),
                new Class<?>[]{MonitorQueryPort.class},
                (proxy, method, args) -> {
                    if ("selectMonitorParaByDeviceCodeAndParaIndex".equals(method.getName())) {
                        forwarded.set(args);
                        return rows;
                    }

                    if (List.class.equals(method.getReturnType())) {
                        return List.of();
                    }
                    if (Map.class.equals(method.getReturnType())) {
                        return Map.of();
                    }
                    return null;
                });
        return new MonitorController(stub, new MonitorAggregateService(stub), "");
    }

    private static Map<String, Object> row(int id, String deviceCode, String paraName, int paraIndex) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("deviceCode", deviceCode);
        r.put("paraName", paraName);
        r.put("paraIndex", paraIndex);
        r.put("paraNameCN", null);
        return r;
    }

    @Test
    void zeroRowsIsEmptyStateNotError() {
        Map<String, Object> body = controllerReturning(List.of())
                .selectMonitorParaByDeviceCodeAndParaIndex("c13", 6);
        assertEquals(0, body.get("code"), "0 行是老实现的『查不到』，不是业务失败");
        assertEquals("", body.get("msg"));
        assertNull(body.get("data"));
    }

    @Test
    void oneRowReturnsTheWholeRowWithFiveColumns() {
        Map<String, Object> only = row(612, "c13", "wu_sc_jsljll", 1);
        Map<String, Object> body = controllerReturning(List.of(only))
                .selectMonitorParaByDeviceCodeAndParaIndex("c13", 1);
        assertEquals(0, body.get("code"));

        assertSame(only, body.get("data"), "1 行应原样返回整行，不裁剪、不包装");
        assertEquals(java.util.Set.of("id", "deviceCode", "paraName", "paraIndex", "paraNameCN"),
                ((Map<?, ?>) body.get("data")).keySet());
    }

    @Test
    void multipleRowsFailWithoutPickingOne() {
        List<Map<String, Object>> two = List.of(
                row(1, "c119", "wu_xj_ljll", 7),
                row(2, "c119", "wu_xj_yll", 7));
        Map<String, Object> body = controllerReturning(two)
                .selectMonitorParaByDeviceCodeAndParaIndex("c119", 7);
        assertEquals(1, body.get("code"), ">1 行照抄老 selectOne 的 TooManyResults 结局");
        assertEquals("", body.get("msg"), "老 catch 传的仍是空串，不是错误描述");
        assertNull(body.get("data"), "绝不悄悄取第一条：那张表没有 ORDER BY，取哪条等于替业务猜点位");
    }

    @Test
    void missingParamsAreForwardedAsNullInsteadOfBindingError() {
        controllerReturning(List.of()).selectMonitorParaByDeviceCodeAndParaIndex(null, null);
        Object[] sent = forwarded.get();
        assertTrue(sent != null && sent.length == 2, "两个入参都应到达查询出口");
        assertNull(sent[0]);
        assertNull(sent[1]);
    }
}
