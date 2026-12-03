package com.l3water.gis.layer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.l3water.gis.layer.GisQueryPort.LineFilter;
import com.l3water.gis.layer.GisQueryPort.PointFilter;
import com.l3water.gis.layer.GisQueryPort.RoadExtent;
import com.l3water.gis.layer.GisQueryPort.StatRows;
import com.l3water.gis.layer.GisQueryPort.ValvePage;

final class StubQueryPort implements GisQueryPort {

    static final String LINE_GEOM =
            "{\"type\":\"LineString\",\"coordinates\":[[116.178,39.931],[116.179,39.932]]}";
    static final String BAD_GEOM = "not-a-json";
    static final String POINT_GEOM = "{\"type\":\"Point\",\"coordinates\":[116.1788,39.9317]}";

    final List<Map<String, Object>> lines = new ArrayList<>();
    final List<Map<String, Object>> points = new ArrayList<>();

    double[] lastStatBBox;
    int statCalls;

    StubQueryPort() {
        lines.add(line(1, "PE", "200", "Open", "120.5", "学院路 8 号", LINE_GEOM,
                116.1780, 39.9310, 116.1790, 39.9320));
        lines.add(line(2, "铸铁", "150", "Open", "88.0", "学院路 9 号", BAD_GEOM,
                116.1790, 39.9320, 116.1800, 39.9330));
        points.add(point(1, "节点", "弯头", "PE", "200", null, "学院路 8 号", POINT_GEOM,
                116.1788, 39.9317, 116.1788, 39.9317));
        points.add(point(2, "阀门", "阀门井", "铸铁", "150", "关闭", "学院路 2 号", POINT_GEOM,
                116.1790, 39.9320, 116.1790, 39.9320));
    }

    private Map<String, Object> line(int id, String material, String diameter, String status,
            String length, String address, String geom, double minX, double minY, double maxX,
            double maxY) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("OBJECTID", id);
        m.put("MATERIAL", material);
        m.put("D_S", diameter);
        m.put("ROAD", null);
        m.put("ADDRESS", address);
        m.put("STATUS", status);
        m.put("S_POINT", "P" + id);
        m.put("E_POINT", "P" + (id + 1));
        m.put("LLENGTH", length);
        m.put("GEOM_LL", geom);
        m.put("LL_XMIN", minX);
        m.put("LL_YMIN", minY);
        m.put("LL_XMAX", maxX);
        m.put("LL_YMAX", maxY);
        return m;
    }

    private Map<String, Object> point(int id, String scode, String feature, String material,
            String spec, String onoff, String address, String geom, double minX, double minY,
            double maxX, double maxY) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("OBJECTID", id);
        m.put("SCODE", scode);
        m.put("FEATURE", feature);
        m.put("PNO", "P" + id);
        m.put("MATERIAL", material);
        m.put("SPEC", spec);
        m.put("DEEP", "1.5");
        m.put("ROAD", null);
        m.put("ADDRESS", address);
        m.put("ONOFF", onoff);
        m.put("STAURS", null);
        m.put("EXP_NO", "P" + id);
        m.put("GEOM_LL", geom);
        m.put("LL_XMIN", minX);
        m.put("LL_YMIN", minY);
        m.put("LL_XMAX", maxX);
        m.put("LL_YMAX", maxY);
        return m;
    }

    @Override
    public List<Map<String, Object>> lines(double[] bbox) {
        return copy(lines);
    }

    @Override
    public List<Map<String, Object>> lines(double[] bbox, String road) {
        return copy(lines);
    }

    @Override
    public List<Map<String, Object>> points(double[] bbox) {
        return copy(points);
    }

    @Override
    public List<Map<String, Object>> points(double[] bbox, String road) {
        return copy(points);
    }

    @Override
    public List<Map<String, Object>> linesByAddress(double[] bbox, String address) {
        return copy(lines);
    }

    @Override
    public List<Map<String, Object>> pointsByAddress(double[] bbox, String address) {
        return copy(points);
    }

    @Override
    public RoadExtent resolveRoadExtent(String keyword) {
        return RoadExtent.NONE;
    }

    @Override
    public ValvePage valves(String pno, String material, String spec, int pageNo, int pageSize) {
        return new ValvePage(List.of(), pageNo, pageSize, 0, 0);
    }

    @Override
    public int updateValveOnOff(long objectId, String onoff) {
        return 0;
    }

    @Override
    public List<Map<String, Object>> linesByFilter(LineFilter filter) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : lines) {
            if (filter.material() != null && !filter.material().equals(row.get("MATERIAL"))) {
                continue;
            }
            if (filter.status() != null && !filter.status().equals(row.get("STATUS"))) {
                continue;
            }
            if (!inDiameter(row.get("D_S"), filter.minDiameter(), filter.maxDiameter())) {
                continue;
            }
            if (!keyword(row, filter.keyword())) {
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
        for (Map<String, Object> row : points) {
            if (filter.pointType() != null && !filter.pointType().equals(row.get("SCODE"))) {
                continue;
            }
            if (filter.feature() != null && !filter.feature().equals(row.get("FEATURE"))) {
                continue;
            }
            if (filter.material() != null && !filter.material().equals(row.get("MATERIAL"))) {
                continue;
            }
            if (filter.onoff() != null && !filter.onoff().equals(row.get("ONOFF"))) {
                continue;
            }
            if (!keyword(row, filter.keyword())) {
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
        statCalls++;
        lastStatBBox = bbox;
        return new StatRows(stripGeometry(lines), stripGeometry(points));
    }

    private List<Map<String, Object>> stripGeometry(List<Map<String, Object>> src) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : src) {
            Map<String, Object> copy = new LinkedHashMap<>(row);
            copy.remove("GEOM_LL");
            out.add(copy);
        }
        return out;
    }

    private boolean inDiameter(Object value, Double min, Double max) {
        if (min == null && max == null) {
            return true;
        }
        double d = Double.parseDouble(String.valueOf(value));
        return (min == null || d >= min) && (max == null || d <= max);
    }

    private boolean keyword(Map<String, Object> row, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return true;
        }
        return String.valueOf(row.get("ADDRESS")).contains(keyword);
    }

    private List<Map<String, Object>> copy(List<Map<String, Object>> src) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : src) {
            out.add(new LinkedHashMap<>(row));
        }
        return out;
    }
}
