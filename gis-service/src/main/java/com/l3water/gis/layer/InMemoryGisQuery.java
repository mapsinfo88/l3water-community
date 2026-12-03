package com.l3water.gis.layer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import com.l3water.gis.layer.GisQueryPort.LineFilter;
import com.l3water.gis.layer.GisQueryPort.PointFilter;
import com.l3water.gis.layer.GisQueryPort.StatRows;

@Configuration
@Profile("test")
public class InMemoryGisQuery {

    @Bean
    public GisQueryPort inMemoryGisQueryPort() {
        return new Impl();
    }

    static class Impl implements GisQueryPort {

        private static final List<Map<String, Object>> LINES = new ArrayList<>();
        private static final List<Map<String, Object>> POINTS = new ArrayList<>();

        static {
            LINES.add(line(1, "PE", "200", "学院路", "Open", "P1", "P2", "120.5", "学院路 8 号",
                    "{\"type\":\"LineString\",\"coordinates\":[[116.178,39.931],[116.179,39.932]]}"));
            LINES.add(line(2, "铸铁", "150", "学院路", "Open", "P2", "P3", "88.0", "学院路 9 号",
                    "not-a-json"));
            POINTS.add(point(1, "节点", "变径点", "P1", "PE", "200", "1.5", "学院路", "Open", "正常",
                    "P1", "学院路 8 号", "{\"type\":\"Point\",\"coordinates\":[116.17884143,39.93171961]}"));
            POINTS.add(point(2, "阀门", "阀门井", "P2", "铸铁", "150", "2.0", "学院路", "Close", "正常",
                    "P2", "学院路 2 号", "{\"type\":\"Point\",\"coordinates\":[116.179,39.932]}"));
        }

        private static final double[] FIXTURE_BOX = {116.1779, 39.9309, 116.1801, 39.9331};

        private static Map<String, Object> line(int id, String material, String ds, String road, String status,
                String sPoint, String ePoint, String len, String address, String geom) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("OBJECTID", id);
            m.put("MATERIAL", material);
            m.put("D_S", ds);
            m.put("ROAD", road);
            m.put("ADDRESS", address);
            m.put("STATUS", status);
            m.put("S_POINT", sPoint);
            m.put("E_POINT", ePoint);
            m.put("LLENGTH", len);
            m.put("GEOM_LL", geom);

            m.put("LL_XMIN", 116.178 + id * 0.001);
            m.put("LL_YMIN", 39.931 + id * 0.001);
            m.put("LL_XMAX", 116.179 + id * 0.001);
            m.put("LL_YMAX", 39.932 + id * 0.001);
            return m;
        }

        private static Map<String, Object> point(int id, String scode, String feature, String pno, String material,
                String spec, String deep, String road, String onoff, String staurs, String expNo,
                String address, String geom) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("OBJECTID", id);
            m.put("SCODE", scode);
            m.put("FEATURE", feature);
            m.put("PNO", pno);
            m.put("MATERIAL", material);
            m.put("SPEC", spec);
            m.put("DEEP", deep);
            m.put("ROAD", road);
            m.put("ADDRESS", address);
            m.put("ONOFF", onoff);
            m.put("STAURS", staurs);
            m.put("EXP_NO", expNo);
            m.put("GEOM_LL", geom);

            m.put("LL_XMIN", 116.178 + id * 0.001);
            m.put("LL_YMIN", 39.931 + id * 0.001);
            m.put("LL_XMAX", 116.179 + id * 0.001);
            m.put("LL_YMAX", 39.932 + id * 0.001);
            return m;
        }

        @Override
        public List<Map<String, Object>> lines(double[] bbox) {
            return copy(LINES);
        }

        @Override
        public List<Map<String, Object>> lines(double[] bbox, String road) {
            return filter(LINES, road, "ROAD");
        }

        @Override
        public List<Map<String, Object>> points(double[] bbox) {
            return copy(POINTS);
        }

        @Override
        public List<Map<String, Object>> points(double[] bbox, String road) {
            return filter(POINTS, road, "ROAD");
        }

        @Override
        public List<Map<String, Object>> linesByAddress(double[] bbox, String address) {
            return filter(LINES, address, "ADDRESS");
        }

        @Override
        public List<Map<String, Object>> pointsByAddress(double[] bbox, String address) {
            return filter(POINTS, address, "ADDRESS");
        }

        @Override
        public RoadExtent resolveRoadExtent(String keyword) {
            String kw = keyword == null ? "" : keyword.trim();
            if (kw.isEmpty()) {
                return RoadExtent.NONE;
            }
            int lineCount = filter(LINES, kw, "ROAD").size() + filter(LINES, kw, "ADDRESS").size();
            int pointCount = filter(POINTS, kw, "ROAD").size() + filter(POINTS, kw, "ADDRESS").size();
            if (lineCount == 0 && pointCount == 0) {
                return RoadExtent.NONE;
            }
            return new RoadExtent(FIXTURE_BOX[0], FIXTURE_BOX[1], FIXTURE_BOX[2], FIXTURE_BOX[3],
                    "address", lineCount, pointCount, kw);
        }

        private List<Map<String, Object>> filter(List<Map<String, Object>> src, String keyword, String column) {
            if (keyword == null || keyword.isBlank()) {
                return copy(src);
            }
            String kw = keyword.trim();
            return src.stream()
                    .filter(r -> {
                        Object v = r.get(column);
                        return v != null && v.toString().contains(kw);
                    })
                    .map(r -> new LinkedHashMap<>(r))
                    .collect(java.util.stream.Collectors.toList());
        }

        @Override
        public List<Map<String, Object>> linesByFilter(LineFilter filter) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> row : LINES) {
                if (!same(row, "MATERIAL", filter.material())
                        || !same(row, "STATUS", filter.status())
                        || !inDiameter(row.get("D_S"), filter.minDiameter(), filter.maxDiameter())
                        || !keywordHit(row, filter.keyword())
                        || !overlaps(row, filter.bbox())) {
                    continue;
                }
                out.add(new LinkedHashMap<>(row));
                if (out.size() >= filter.limit()) {
                    break;
                }
            }
            return out;
        }

        @Override
        public List<Map<String, Object>> pointsByFilter(PointFilter filter) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> row : POINTS) {
                if (!same(row, "SCODE", filter.pointType())
                        || !same(row, "FEATURE", filter.feature())
                        || !same(row, "MATERIAL", filter.material())
                        || !same(row, "ONOFF", filter.onoff())
                        || !keywordHit(row, filter.keyword())
                        || !overlaps(row, filter.bbox())) {
                    continue;
                }
                out.add(new LinkedHashMap<>(row));
                if (out.size() >= filter.limit()) {
                    break;
                }
            }
            return out;
        }

        @Override
        public StatRows statRows(double[] bbox) {
            return new StatRows(statCopy(LINES, bbox), statCopy(POINTS, bbox));
        }

        private List<Map<String, Object>> statCopy(List<Map<String, Object>> src, double[] bbox) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> row : src) {
                if (!overlaps(row, bbox)) {
                    continue;
                }
                Map<String, Object> copy = new LinkedHashMap<>(row);
                copy.remove("GEOM_LL");
                out.add(copy);
            }
            return out;
        }

        private boolean same(Map<String, Object> row, String column, String expected) {
            if (expected == null || expected.isBlank()) {
                return true;
            }
            Object value = row.get(column);
            return value != null && value.toString().trim().equals(expected.trim());
        }

        private boolean inDiameter(Object value, Double min, Double max) {
            if (min == null && max == null) {
                return true;
            }
            double d;
            try {
                d = Double.parseDouble(String.valueOf(value).trim());
            } catch (RuntimeException e) {
                return false;
            }
            return (min == null || d >= min) && (max == null || d <= max);
        }

        private boolean keywordHit(Map<String, Object> row, String keyword) {
            if (keyword == null || keyword.isBlank()) {
                return true;
            }
            String kw = keyword.trim();
            return String.valueOf(row.get("ROAD")).contains(kw)
                    || String.valueOf(row.get("ADDRESS")).contains(kw);
        }

        private boolean overlaps(Map<String, Object> row, double[] bbox) {
            if (bbox == null) {
                return true;
            }
            double minX = ((Number) row.get("LL_XMIN")).doubleValue();
            double minY = ((Number) row.get("LL_YMIN")).doubleValue();
            double maxX = ((Number) row.get("LL_XMAX")).doubleValue();
            double maxY = ((Number) row.get("LL_YMAX")).doubleValue();
            return minX <= bbox[2] && maxX >= bbox[0] && minY <= bbox[3] && maxY >= bbox[1];
        }

        @Override
        public ValvePage valves(String pno, String material, String spec, int pageNo, int pageSize) {

            return new ValvePage(copy(POINTS.subList(1, 2)), pageNo, pageSize, 1, 1);
        }

        @Override
        public int updateValveOnOff(long objectId, String onoff) {
            return objectId == 2 ? 1 : 0;
        }

        private List<Map<String, Object>> copy(List<Map<String, Object>> src) {
            List<Map<String, Object>> out = new ArrayList<>();
            src.forEach(r -> out.add(new LinkedHashMap<>(r)));
            return out;
        }
    }
}
