package com.l3water.domain.geo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeoExtentTest {

    private final GeoExtent extent = new GeoExtent(120.0, 30.0, 120.5, 30.5);

    @Test
    void 范围内包含_含边界() {
        assertTrue(extent.contains(new GeoPoint(120.25, 30.25)));
        assertTrue(extent.contains(new GeoPoint(120.0, 30.0)));
        assertTrue(extent.contains(new GeoPoint(120.5, 30.5)));
    }

    @Test
    void 范围外不包含() {
        assertFalse(extent.contains(new GeoPoint(121.0, 30.25)));
        assertFalse(extent.contains(new GeoPoint(120.25, 31.0)));
    }

    @Test
    void 空点不算包含() {
        assertFalse(extent.contains(null));
    }

    @Test
    void 任一为空则不构造() {
        assertNull(GeoExtent.ofNullable(null, 30.0, 120.5, 30.5));
    }

    @Test
    void 宽高() {
        assertEquals(0.5, extent.width(), 1e-9);
        assertEquals(0.5, extent.height(), 1e-9);
    }
}
