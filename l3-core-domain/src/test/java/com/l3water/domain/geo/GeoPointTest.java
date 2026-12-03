package com.l3water.domain.geo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeoPointTest {

    @Test
    void 正常坐标可信() {
        assertTrue(new GeoPoint(120.123, 30.456).isPlausible());
    }

    @Test
    void 原点不可信() {
        assertFalse(new GeoPoint(0.0, 0.0).isPlausible());
    }

    @Test
    void 越界不可信() {
        assertFalse(new GeoPoint(200.0, 30.0).isPlausible());
        assertFalse(new GeoPoint(120.0, 95.0).isPlausible());
    }

    @Test
    void 可空构造不为空值造零坐标() {
        assertNull(GeoPoint.ofNullable(null, 30.0));
        assertNull(GeoPoint.ofNullable(120.0, null));
        assertNotNull(GeoPoint.ofNullable(120.0, 30.0));
    }

    @Test
    void 构造时不抛异常_由调用方按isPlausible决定是否展示() {

        GeoPoint dirty = new GeoPoint(-999.0, -999.0);
        assertFalse(dirty.isPlausible());
    }
}
