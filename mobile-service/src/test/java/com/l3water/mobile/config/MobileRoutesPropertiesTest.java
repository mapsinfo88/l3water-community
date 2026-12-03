package com.l3water.mobile.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

class MobileRoutesPropertiesTest {

    private MobileRoutesProperties props() {
        MobileRoutesProperties p = new MobileRoutesProperties();
        p.setUpstream(Map.of(
                "dispatch", "http://localhost:8187/vdms/",
                "leak", "http://localhost:8184/vdms"));
        p.setRoutes(Map.of(
                "0", "dispatch:/workLeak/submitLeakMobile:/workLeak/finishLeakMobile",
                "7", "leak:/leak/go2LeakMobileTask"));
        return p;
    }

    @Test
    void 两段式路由能分别取到提交与结单路径() {
        MobileRoutesProperties.Route r = props().route("0");

        assertNotNull(r);
        assertTrue(r.hasSeparateFinish());
        assertEquals("dispatch", r.domain());

        assertEquals("http://localhost:8187/vdms", r.baseUrl());
        assertEquals("http://localhost:8187/vdms/workLeak/submitLeakMobile", r.urlFor("submit"));
        assertEquals("http://localhost:8187/vdms/workLeak/finishLeakMobile", r.urlFor("finish"));
    }

    @Test
    void 单段配置两个动作都走同一路径() {
        MobileRoutesProperties.Route r = props().route("7");

        assertNotNull(r);
        assertFalse(r.hasSeparateFinish());
        assertEquals("http://localhost:8184/vdms/leak/go2LeakMobileTask", r.urlFor("submit"));
        assertEquals("http://localhost:8184/vdms/leak/go2LeakMobileTask", r.urlFor("finish"));
    }

    @Test
    void 未知动作按提交处理而不是结单() {
        MobileRoutesProperties.Route r = props().route("0");

        assertEquals(r.submitPath(), r.pathFor("whatever"));
        assertEquals(r.submitPath(), r.pathFor(null));
    }

    @Test
    void start动作走接单端点且旧三段式配置按约定推导() {

        MobileRoutesProperties explicit = new MobileRoutesProperties();
        explicit.setUpstream(Map.of("dispatch", "http://localhost:8187/vdms"));
        explicit.setRoutes(Map.of("0",
                "dispatch:/workLeak/submitLeakMobile:/workLeak/finishLeakMobile:/workLeak/acceptLeakTask"));
        MobileRoutesProperties.Route r = explicit.route("0");
        assertEquals("/workLeak/acceptLeakTask", r.pathFor("start"));

        MobileRoutesProperties.Route legacy = props().route("0");
        assertEquals("http://localhost:8187/vdms/workLeak/acceptLeakTask", legacy.urlFor("start"));
    }

    @Test
    void 拒单动作走拒单端点且旧四段式配置按约定推导() {

        MobileRoutesProperties explicit = new MobileRoutesProperties();
        explicit.setUpstream(Map.of("dispatch", "http://localhost:8187/vdms"));
        explicit.setRoutes(Map.of("0",
                "dispatch:/workLeak/submitLeakMobile:/workLeak/finishLeakMobile"
                        + ":/workLeak/acceptLeakTask:/workLeak/refuseLeakTask"));
        MobileRoutesProperties.Route r = explicit.route("0");
        assertTrue(r.hasRefuse());
        assertEquals("http://localhost:8187/vdms/workLeak/refuseLeakTask", r.urlFor("refuse"));

        assertEquals("/workLeak/refuseLeakTask", r.pathFor("refuse"));

        MobileRoutesProperties.Route legacy = props().route("0");
        assertTrue(legacy.hasRefuse());
        assertEquals("http://localhost:8187/vdms/workLeak/refuseLeakTask", legacy.urlFor("refuse"));
    }

    @Test
    void 计划任务单端点没有拒单路径() {
        MobileRoutesProperties.Route r = props().route("7");

        assertFalse(r.hasRefuse(), "计划任务线未接拒单，不能推导出拒单端点");
        assertEquals("", r.pathFor("refuse"));
    }

    @Test
    void 未登记的taskType返回null() {
        assertNull(props().route("99"));
        assertNull(props().route(null));
    }

    @Test
    void 域名未配置或路径为空时返回null() {
        MobileRoutesProperties p = new MobileRoutesProperties();
        p.setUpstream(Map.of("leak", "http://localhost:8184/vdms"));
        p.setRoutes(Map.of(
                "0", "dispatch:/workLeak/submitLeakMobile",
                "1", "leak:"));
        assertNull(p.route("0"));
        assertNull(p.route("1"));
    }
}
