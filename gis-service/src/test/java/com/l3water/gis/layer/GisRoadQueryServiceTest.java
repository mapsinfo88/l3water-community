package com.l3water.gis.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class GisRoadQueryServiceTest {

    private static final String LINE_GEOM =
            "{\"type\":\"LineString\",\"coordinates\":[[116.178,39.931],[116.179,39.932]]}";
    private static final String POINT_GEOM = "{\"type\":\"Point\",\"coordinates\":[116.1788,39.9317]}";

    @Test
    void roadLayerSourceQueriesByCorridorBboxNotByKeyword() {
        StubPort port = new StubPort();
        port.extent = new GisQueryPort.RoadExtent(116.17, 39.93, 116.18, 39.94,
                "road-layer", 0, 0, "学院路");
        GisRoadQueryService service = service(port);

        Map<String, Object> data = service.query("学院");

        assertEquals("road-layer", data.get("extentSource"));
        assertTrue(port.bboxCalls > 0, "有中心线时应按范围查，不应按属性查");
        assertEquals(0, port.addressCalls, "不该走地址口径");

        double[] expected = new GisQueryPort.RoadExtent(116.17, 39.93, 116.18, 39.94,
                "road-layer", 0, 0, "学院路").bufferKm(GisRoadQueryService.DEFAULT_BUFFER_KM).bbox();
        assertEquals(expected[0], port.lastBbox[0], 1e-6);
        assertEquals(expected[1], port.lastBbox[1], 1e-6);
        assertEquals(expected[2], port.lastBbox[2], 1e-6);
        assertEquals(expected[3], port.lastBbox[3], 1e-6);
        assertTrue(port.lastBbox[0] < 116.17, "范围未缓冲：" + port.lastBbox[0]);
        assertEquals(true, data.get("bufferApplied"));
        assertEquals(GisRoadQueryService.DEFAULT_BUFFER_KM,
                ((Number) data.get("bufferKm")).doubleValue(), 1e-9);
        Map<?, ?> summary = (Map<?, ?>) data.get("summary");
        assertEquals(1, summary.get("lineCount"));
    }

    @Test
    void largerBufferKmWidensTheCorridor() {
        StubPort port = new StubPort();
        port.extent = new GisQueryPort.RoadExtent(116.17, 39.93, 116.18, 39.94,
                "road-layer", 0, 0, "学院路");
        GisRoadQueryService service = service(port);

        service.query("学院", 0.025);
        double narrow = port.lastBbox[2] - port.lastBbox[0];
        service.query("学院", 1.0);
        double wide = port.lastBbox[2] - port.lastBbox[0];

        assertTrue(wide > narrow + 0.02, "1 km 缓冲应显著宽于 0.025 km：" + narrow + " → " + wide);

        double dLon = (wide - 0.01) / 2;
        assertTrue(dLon > 0.011 && dLon < 0.013, "经度缓冲换算不符：" + dLon);
    }

    @Test
    void addressSourceQueriesByAttributeAndKeepsExtentForLocating() {
        StubPort port = new StubPort();
        port.extent = new GisQueryPort.RoadExtent(116.1553, 39.9235, 116.1789, 39.928,
                "address", 127, 143, "金苹路");
        GisRoadQueryService service = service(port);

        Map<String, Object> data = service.query("金苹路", 1.0);

        assertEquals("address", data.get("extentSource"));
        assertTrue(port.addressCalls > 0, "没有中心线时必须走地址精确匹配");
        assertEquals(0, port.bboxCalls, "不该拿并集矩形做空间扩展（会多捞邻路管线）");

        assertEquals(false, data.get("bufferApplied"));
        assertEquals(1.0, ((Number) data.get("bufferKm")).doubleValue(), 1e-9);

        Map<?, ?> extent = (Map<?, ?>) data.get("extent");
        assertNotNull(extent);
        assertEquals(116.1553, ((Number) extent.get("minX")).doubleValue(), 1e-6);
    }

    @Test
    void unknownRoadReturnsEmptyWithNullExtent() {
        StubPort port = new StubPort();
        port.extent = GisQueryPort.RoadExtent.NONE;
        GisRoadQueryService service = service(port);

        Map<String, Object> data = service.query("不存在的路名");

        assertEquals("none", data.get("extentSource"));
        assertNull(data.get("extent"));
        Map<?, ?> summary = (Map<?, ?>) data.get("summary");
        assertEquals(0, summary.get("lineCount"));
        assertEquals(0, summary.get("pointCount"));
    }

    @Test
    void extentIsCachedWithinTtlAndSkippedWhenUnresolved() {
        StubPort port = new StubPort();
        port.extent = new GisQueryPort.RoadExtent(116.1553, 39.9235, 116.1789, 39.928,
                "address", 127, 143, "金苹路");
        GisRoadQueryService service = service(port);

        assertEquals(false, service.query("金苹路").get("extentCached"));
        assertEquals(true, service.query("金苹路").get("extentCached"));
        assertEquals(1, port.resolveCalls, "TLL 内不该重复解析范围");

        port.extent = GisQueryPort.RoadExtent.NONE;
        service.query("新补的路");
        service.query("新补的路");
        assertEquals(3, port.resolveCalls);
    }

    private GisRoadQueryService service(StubPort port) {
        GisLayerService layers = new GisLayerService(port, 600_000L);
        return new GisRoadQueryService(layers, port, 600_000L);
    }

    private static final class StubPort implements GisQueryPort {

        RoadExtent extent = RoadExtent.NONE;
        int resolveCalls;
        int bboxCalls;
        int addressCalls;
        double[] lastBbox;

        @Override
        public List<Map<String, Object>> lines(double[] bbox) {
            record(bbox);
            return lines();
        }

        @Override
        public List<Map<String, Object>> lines(double[] bbox, String road) {
            record(bbox);
            return lines();
        }

        @Override
        public List<Map<String, Object>> points(double[] bbox) {
            return points();
        }

        @Override
        public List<Map<String, Object>> points(double[] bbox, String road) {
            return points();
        }

        @Override
        public List<Map<String, Object>> linesByAddress(double[] bbox, String address) {
            addressCalls++;
            return lines();
        }

        @Override
        public List<Map<String, Object>> pointsByAddress(double[] bbox, String address) {
            addressCalls++;
            return points();
        }

        @Override
        public RoadExtent resolveRoadExtent(String keyword) {
            resolveCalls++;
            return extent;
        }

        @Override
        public ValvePage valves(String pno, String material, String spec, int pageNo, int pageSize) {
            return new ValvePage(List.of(), pageNo, pageSize, 0, 0);
        }

        @Override
        public int updateValveOnOff(long objectId, String onoff) {
            return 0;
        }

        private void record(double[] bbox) {
            if (bbox != null) {
                bboxCalls++;
                lastBbox = bbox;
            }
        }

        private List<Map<String, Object>> lines() {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("OBJECTID", 1);
            row.put("MATERIAL", "PE");
            row.put("D_S", "DN200");
            row.put("ROAD", null);
            row.put("STATUS", "Open");
            row.put("S_POINT", "P1");
            row.put("E_POINT", "P2");
            row.put("LLENGTH", "120.5");
            row.put("GEOM_LL", LINE_GEOM);
            List<Map<String, Object>> rows = new ArrayList<>();
            rows.add(row);
            return rows;
        }

        private List<Map<String, Object>> points() {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("OBJECTID", 2);
            row.put("SCODE", "阀门");
            row.put("FEATURE", "阀门井");
            row.put("PNO", "P2");
            row.put("MATERIAL", "铸铁");
            row.put("SPEC", "DN150");
            row.put("DEEP", "2.0");
            row.put("ROAD", null);
            row.put("ONOFF", "Close");
            row.put("STAURS", "正常");
            row.put("EXP_NO", "P2");
            row.put("GEOM_LL", POINT_GEOM);
            List<Map<String, Object>> rows = new ArrayList<>();
            rows.add(row);
            return rows;
        }
    }
}
