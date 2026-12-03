package com.l3water.gis.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.l3water.gis.layer.GisAttributeQueryService.AttributeQuery;

class GisAttributeQueryServiceTest {

    private static GisAttributeQueryService service(StubQueryPort port) {
        return new GisAttributeQueryService(new GisLayerService(port, 600_000L), port);
    }

    private static AttributeQuery query(String target, String material, String status,
            Double min, Double max, String pointType, String feature, String onoff, String keyword,
            List<Double> bbox, Integer limit) {
        return new AttributeQuery(target, material, status, min, max, pointType, feature, onoff,
                keyword, bbox, limit, null);
    }

    private static AttributeQuery queryWithRings(List<List<List<Double>>> rings) {
        return new AttributeQuery(null, null, null, null, null, null, null, null, null, null,
                null, rings);
    }

    private static List<List<List<Double>>> squareRings(double minX, double minY, double maxX,
            double maxY) {
        List<List<List<Double>>> rings = new ArrayList<>();
        List<List<Double>> ring = new ArrayList<>();
        ring.add(List.of(minX, minY));
        ring.add(List.of(maxX, minY));
        ring.add(List.of(maxX, maxY));
        ring.add(List.of(minX, maxY));
        ring.add(List.of(minX, minY));
        rings.add(ring);
        return rings;
    }

    @Test
    void emptyConditionsAreRejectedInsteadOfFallingBackToFullScan() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service(new StubQueryPort()).query(query(null, null, null, null, null, null,
                        null, null, null, null, null)));
        assertTrue(e.getMessage().contains("至少选择一个条件"), e.getMessage());
    }

    @Test
    void materialFilterReturnsRenderedFeaturesAndLengthSum() {
        Map<String, Object> data = service(new StubQueryPort())
                .query(query(null, "PE", null, null, null, null, null, null, null, null, null));

        Map<?, ?> summary = (Map<?, ?>) data.get("summary");
        assertEquals(1, summary.get("lineCount"));
        assertEquals(1, summary.get("pointCount"));
        assertEquals(120.5, ((Number) summary.get("totalLength")).doubleValue(), 1e-6);

        assertEquals(0, summary.get("valveCount"));

        Map<?, ?> applied = (Map<?, ?>) data.get("applied");
        assertEquals("PE", applied.get("material"));
        assertEquals("both", applied.get("target"));
    }

    @Test
    void badGeometryIsSkippedButStillCountsAsTruncationRisk() {

        Map<String, Object> data = service(new StubQueryPort())
                .query(query(null, "铸铁", null, null, null, null, null, null, null, null, 1));
        Map<?, ?> summary = (Map<?, ?>) data.get("summary");
        assertEquals(0, summary.get("lineCount"));
        assertEquals(1, summary.get("pointCount"), "铸铁管点仍应命中");
        Map<?, ?> truncated = (Map<?, ?>) data.get("truncated");
        assertEquals(true, truncated.get("lines"), "查库行数到达上限就必须报截断");
    }

    @Test
    void targetLineSkipsPointQueryEntirely() {
        Map<String, Object> data = service(new StubQueryPort())
                .query(query("line", "PE", null, null, null, null, null, null, null, null, null));
        Map<?, ?> summary = (Map<?, ?>) data.get("summary");
        assertEquals(1, summary.get("lineCount"));
        assertEquals(0, summary.get("pointCount"));
        Map<?, ?> truncated = (Map<?, ?>) data.get("truncated");
        assertEquals(false, truncated.get("points"));
    }

    @Test
    void diameterRangeUsesNumericComparisonNotTextComparison() {

        Map<String, Object> data = service(new StubQueryPort())
                .query(query(null, null, null, 150.0, 200.0, null, null, null, null, null, null));
        Map<?, ?> summary = (Map<?, ?>) data.get("summary");
        assertEquals(1, summary.get("lineCount"), "两条都落入区间，但 150 那条几何坏了，渲染只剩 1 条");
    }

    @Test
    void limitIsClampedToServiceMaximum() {
        Map<String, Object> data = service(new StubQueryPort())
                .query(query(null, "PE", null, null, null, null, null, null, null, null, 999_999));
        Map<?, ?> summary = (Map<?, ?>) data.get("summary");
        assertEquals(GisAttributeQueryService.MAX_LIMIT, summary.get("limit"));
    }

    @Test
    void illegalBboxIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service(new StubQueryPort())
                .query(query(null, null, null, null, null, null, null, null, null,
                        List.of(116.1, 39.9, Double.NaN, 39.95), null)));
        assertThrows(IllegalArgumentException.class, () -> service(new StubQueryPort())
                .query(query(null, null, null, null, null, null, null, null, null,
                        List.of(116.2, 39.9, 116.1, 39.95), null)));
    }

    @Test
    void unknownTargetIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service(new StubQueryPort())
                .query(query("pipe", "PE", null, null, null, null, null, null, null, null, null)));
    }

    @Test
    void keywordMatchesAddressBecauseRoadColumnIsEmpty() {
        Map<String, Object> data = service(new StubQueryPort())
                .query(query(null, null, null, null, null, null, null, null, "学院路 2", null, null));
        Map<?, ?> summary = (Map<?, ?>) data.get("summary");
        assertEquals(0, summary.get("lineCount"));
        assertEquals(1, summary.get("pointCount"));
    }

    @Test
    void drawnPolygonScopeFiltersByRepresentativePoint() {

        Map<String, Object> data = service(new StubQueryPort())
                .query(queryWithRings(squareRings(116.178, 39.931, 116.1789, 39.9319)));
        Map<?, ?> summary = (Map<?, ?>) data.get("summary");
        assertEquals(1, summary.get("lineCount"), "只有框内的那条管段");
        assertEquals(1, summary.get("pointCount"), "只有框内的那个管点");
        Map<?, ?> applied = (Map<?, ?>) data.get("applied");
        assertNotNull(applied.get("rings"));
    }

    @Test
    void ringsAloneIsAValidConditionNotFallingBackToFullScan() {

        Map<String, Object> data = service(new StubQueryPort())
                .query(queryWithRings(squareRings(116.0, 39.0, 117.0, 40.0)));
        Map<?, ?> summary = (Map<?, ?>) data.get("summary");

        assertEquals(1, summary.get("lineCount"));
        assertEquals(2, summary.get("pointCount"));
    }
}
