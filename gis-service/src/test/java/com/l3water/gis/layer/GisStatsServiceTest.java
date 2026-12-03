package com.l3water.gis.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class GisStatsServiceTest {

    private static GisStatsService service(StubQueryPort port) {
        return new GisStatsService(port, 300_000L);
    }

    @Test
    void totalsCountBothLayersAndSumLength() {
        Map<String, Object> data = service(new StubQueryPort()).stats(null, null);
        assertEquals("all", data.get("scope"));
        assertNull(data.get("scopeBBox"));

        Map<?, ?> totals = (Map<?, ?>) data.get("totals");
        assertEquals(2, totals.get("lineCount"));
        assertEquals(2, totals.get("pointCount"));
        assertEquals(1, totals.get("valveCount"));
        assertEquals(208.5, ((Number) totals.get("totalLength")).doubleValue(), 1e-6);
        assertEquals(104.25, ((Number) totals.get("avgLength")).doubleValue(), 1e-6);
    }

    @Test
    void materialShareIsByLengthAndPointCountIsSeparate() {
        Map<String, Object> data = service(new StubQueryPort()).stats(null, null);
        List<?> rows = (List<?>) data.get("byMaterial");
        assertEquals(2, rows.size());

        Map<?, ?> first = (Map<?, ?>) rows.get(0);
        assertEquals("PE", first.get("key"));
        assertEquals(120.5, ((Number) first.get("length")).doubleValue(), 1e-6);
        assertEquals(1, first.get("lineCount"));
        assertEquals(1, first.get("pointCount"), "管点也应计入材质分布");
        assertEquals(0.578, ((Number) first.get("share")).doubleValue(), 1e-3);
    }

    @Test
    void diameterIsSortedNumericallyNotLexicographically() {
        StubQueryPort port = new StubQueryPort();

        Map<String, Object> row = new java.util.LinkedHashMap<>(port.lines.get(0));
        row.put("OBJECTID", 3);
        row.put("D_S", "1000");
        row.put("LLENGTH", "10");
        port.lines.add(row);

        List<?> rows = (List<?>) service(port).stats(null, null).get("byDiameter");
        List<String> keys = rows.stream().map(r -> String.valueOf(((Map<?, ?>) r).get("key")))
                .toList();
        assertEquals(List.of("150", "200", "1000"), keys);
    }

    @Test
    void addressDimensionFallsBackToAddressColumnWithUnknownBucket() {
        StubQueryPort port = new StubQueryPort();
        port.lines.get(1).put("ADDRESS", null);
        port.points.get(0).put("ADDRESS", null);
        List<?> rows = (List<?>) service(port).stats(null, null).get("byAddress");
        assertTrue(rows.stream().anyMatch(r -> "（未标注地址）".equals(((Map<?, ?>) r).get("key"))),
                "地址缺失必须单独成桶，不能悄悄消失：" + rows);
    }

    @Test
    void polygonScopeKeepsOnlyFeaturesWhoseRepresentativePointIsInside() {
        StubQueryPort port = new StubQueryPort();

        List<double[][]> rings = List.<double[][]>of(new double[][] {
            {116.177, 39.930}, {116.181, 39.930}, {116.181, 39.9319}, {116.177, 39.9319}});

        Map<String, Object> data = service(port).stats(rings, null);
        assertEquals("polygon", data.get("scope"));
        Map<?, ?> totals = (Map<?, ?>) data.get("totals");
        assertEquals(1, totals.get("lineCount"));
        assertEquals(1, totals.get("pointCount"));
        assertEquals(120.5, ((Number) totals.get("totalLength")).doubleValue(), 1e-6);

        assertNotNull(port.lastStatBBox);
        assertEquals(116.177, port.lastStatBBox[0], 1e-9);
        assertEquals(39.9319, port.lastStatBBox[3], 1e-9);
    }

    @Test
    void bboxScopeFiltersByRepresentativePoint() {
        StubQueryPort port = new StubQueryPort();
        Map<String, Object> data = service(port)
                .stats(null, new double[] {116.1794, 39.9324, 116.1806, 39.9336});
        assertEquals("bbox", data.get("scope"));
        Map<?, ?> totals = (Map<?, ?>) data.get("totals");
        assertEquals(1, totals.get("lineCount"), "只有第二条管段的中心在这个盒里");
        assertEquals(0, totals.get("pointCount"));
    }

    @Test
    void degeneratePolygonIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service(new StubQueryPort())
                        .stats(List.<double[][]>of(new double[][] {{116.1, 39.9}}), null));
    }

    @Test
    void facetsAreCachedWithinTtlSoFormOpenDoesNotRescan() {
        StubQueryPort port = new StubQueryPort();
        GisStatsService service = service(port);

        Map<String, Object> first = service.facets();
        int callsAfterFirst = port.statCalls;
        Map<String, Object> second = service.facets();

        assertEquals(callsAfterFirst, port.statCalls, "TTL 内不应重复扫库");
        assertEquals(first.get("materials"), second.get("materials"));
        assertTrue(((List<?>) first.get("diameters")).contains(200));
        assertTrue(((List<?>) first.get("pointTypes")).contains("阀门"));
        assertTrue(((List<?>) first.get("features")).contains("阀门井"));
    }
}
