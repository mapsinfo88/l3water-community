package com.l3water.mobile.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class ReportTypeTest {

    @Test
    void 三种上报映射到已有事件来源() {
        assertEquals("4", ReportType.INSPECT.sourceId());
        assertEquals("2", ReportType.LEAK.sourceId());
        assertEquals("4", ReportType.MAINTAIN.sourceId());
    }

    @Test
    void 稽查与养护靠事件意见区分() {
        assertEquals("稽查上报", ReportType.INSPECT.eventReason());
        assertEquals("养护上报", ReportType.MAINTAIN.eventReason());
        assertEquals("测漏上报", ReportType.LEAK.eventReason());
    }

    @Test
    void 未知类型返回null而不是默认巡检() {
        assertNull(ReportType.of("unknown"));
        assertNull(ReportType.of(null));
        assertEquals(ReportType.LEAK, ReportType.of(" LEAK "));
    }
}
