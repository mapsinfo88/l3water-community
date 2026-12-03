package com.l3water.gis.layer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.l3water.gis.layer.GisQueryPort.LineFilter;
import com.l3water.gis.layer.GisQueryPort.PointFilter;

@Service
public class GisAttributeQueryService {

    public static final int MAX_LIMIT = 3000;
    public static final int DEFAULT_LIMIT = 2000;

    public static final int MAX_KEYWORD_LENGTH = 100;
    public static final double MAX_DIAMETER = 10000;

    private final GisLayerService layers;
    private final GisQueryPort query;
    private final ObjectMapper mapper = new ObjectMapper();

    public GisAttributeQueryService(GisLayerService layers, GisQueryPort query) {
        this.layers = layers;
        this.query = query;
    }

    public record AttributeQuery(String target, String material, String status,
            Double minDiameter, Double maxDiameter, String pointType, String feature,
            String onoff, String keyword, List<Double> bbox, Integer limit,
            List<List<List<Double>>> rings) {
    }

    private record Criteria(String target, String material, String status, Double minDiameter,
            Double maxDiameter, String pointType, String feature, String onoff, String keyword,
            double[] bbox, int limit, List<double[][]> rings) {
    }

    public Map<String, Object> query(AttributeQuery request) {
        Criteria criteria = validate(request);
        boolean wantLines = !"point".equals(criteria.target);
        boolean wantPoints = !"line".equals(criteria.target);
        int limit = criteria.limit();

        PolygonScope scope = PolygonScope.of(criteria.rings());
        double[] sqlBox = scope != null ? scope.bbox() : criteria.bbox();

        List<Map<String, Object>> lineRows = wantLines
                ? query.linesByFilter(new LineFilter(criteria.material(), criteria.status(),
                        criteria.minDiameter(), criteria.maxDiameter(), criteria.keyword(),
                        sqlBox, limit))
                : List.of();
        List<Map<String, Object>> pointRows = wantPoints
                ? query.pointsByFilter(new PointFilter(criteria.material(), criteria.pointType(),
                        criteria.feature(), criteria.onoff(), criteria.keyword(), sqlBox,
                        limit))
                : List.of();

        lineRows = inScope(lineRows, scope);
        pointRows = inScope(pointRows, scope);

        JsonNode lines = wantLines ? read(layers.linesOf(lineRows).body()) : emptyCollection();
        JsonNode points = wantPoints ? read(layers.pointsOf(pointRows).body()) : emptyCollection();
        JsonNode lineFeatures = FeatureSupport.featuresOf(lines);
        JsonNode pointFeatures = FeatureSupport.featuresOf(points);

        double totalLength = 0;
        int valves = 0;
        for (JsonNode feature : lineFeatures) {
            totalLength += FeatureSupport.lengthOf(feature.path("properties"));
        }
        for (JsonNode feature : pointFeatures) {
            if ("阀门".equals(FeatureSupport.textOf(feature.path("properties").path("SCODE")))) {
                valves += 1;
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("lineCount", lineFeatures.size());
        summary.put("pointCount", pointFeatures.size());
        summary.put("valveCount", valves);
        summary.put("totalLength", FeatureSupport.round2(totalLength));
        summary.put("limit", limit);

        Map<String, Object> truncated = new LinkedHashMap<>();

        truncated.put("lines", wantLines && lineRows.size() >= limit);
        truncated.put("points", wantPoints && pointRows.size() >= limit);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("applied", applied(criteria));
        data.put("lines", lines);
        data.put("points", points);
        data.put("summary", summary);
        data.put("truncated", truncated);
        return data;
    }

    private Map<String, Object> applied(Criteria criteria) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("target", criteria.target());
        map.put("material", criteria.material());
        map.put("status", criteria.status());
        map.put("minDiameter", criteria.minDiameter());
        map.put("maxDiameter", criteria.maxDiameter());
        map.put("pointType", criteria.pointType());
        map.put("feature", criteria.feature());
        map.put("onoff", criteria.onoff());
        map.put("keyword", criteria.keyword());
        map.put("bbox", criteria.bbox() == null ? null : box(criteria.bbox()));
        map.put("rings", criteria.rings() == null ? null : criteria.rings());
        return map;
    }

    private Map<String, Object> box(double[] bbox) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("minX", FeatureSupport.round6(bbox[0]));
        map.put("minY", FeatureSupport.round6(bbox[1]));
        map.put("maxX", FeatureSupport.round6(bbox[2]));
        map.put("maxY", FeatureSupport.round6(bbox[3]));
        return map;
    }

    private Criteria validate(AttributeQuery request) {
        AttributeQuery body = request == null ? new AttributeQuery(null, null, null, null, null,
                null, null, null, null, null, null, null) : request;
        String target = blank(body.target()) ? "both" : body.target().trim();
        if (!List.of("line", "point", "both").contains(target)) {
            throw new IllegalArgumentException("查询对象只能是 line / point / both");
        }
        String keyword = blank(body.keyword()) ? null : body.keyword().trim();
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            throw new IllegalArgumentException("关键词过长（最多 " + MAX_KEYWORD_LENGTH + " 字）");
        }
        Double min = checkDiameter(body.minDiameter(), "管径下限");
        Double max = checkDiameter(body.maxDiameter(), "管径上限");
        if (min != null && max != null && min > max) {
            throw new IllegalArgumentException("管径下限不能大于上限");
        }
        double[] bbox = checkBbox(body.bbox());
        List<double[][]> rings = checkRings(body.rings());
        int limit = body.limit() == null ? DEFAULT_LIMIT : body.limit();
        if (limit < 1) {
            throw new IllegalArgumentException("limit 必须大于 0");
        }
        limit = Math.min(limit, MAX_LIMIT);

        Criteria criteria = new Criteria(target, trim(body.material()), trim(body.status()),
                min, max, trim(body.pointType()), trim(body.feature()), trim(body.onoff()),
                keyword, bbox, limit, rings);
        boolean empty = criteria.material() == null && criteria.status() == null
                && criteria.minDiameter() == null && criteria.maxDiameter() == null
                && criteria.pointType() == null && criteria.feature() == null
                && criteria.onoff() == null && criteria.keyword() == null
                && criteria.bbox() == null && criteria.rings() == null;
        if (empty) {
            throw new IllegalArgumentException(
                    "至少选择一个条件（材质 / 管径 / 管点类型 / 节点类型 / 状态 / 地图框选）");
        }
        return criteria;
    }

    private Double checkDiameter(Double value, String label) {
        if (value == null) {
            return null;
        }
        if (!Double.isFinite(value) || value < 0 || value > MAX_DIAMETER) {
            throw new IllegalArgumentException(label + "应在 0 ~ " + (int) MAX_DIAMETER + " mm 之间");
        }
        return value;
    }

    private double[] checkBbox(List<Double> raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        if (raw.size() != 4) {
            throw new IllegalArgumentException("bbox 需要 4 个值：minX,minY,maxX,maxY");
        }
        double[] box = new double[4];
        for (int i = 0; i < 4; i++) {
            Double value = raw.get(i);
            if (value == null || !Double.isFinite(value)) {
                throw new IllegalArgumentException("bbox 含非法数值");
            }
            box[i] = value;
        }
        if (box[0] > box[2] || box[1] > box[3]) {
            throw new IllegalArgumentException("bbox 的最小值不能大于最大值");
        }
        return box;
    }

    private List<double[][]> checkRings(List<List<List<Double>>> raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        List<double[][]> rings = new ArrayList<>();
        for (List<List<Double>> ring : raw) {
            if (ring == null) {
                throw new IllegalArgumentException("区域多边形含空环");
            }
            if (ring.size() < 3) {
                throw new IllegalArgumentException("区域多边形每个环至少需要 3 个顶点");
            }
            double[][] points = new double[ring.size()][];
            for (int i = 0; i < ring.size(); i++) {
                List<Double> point = ring.get(i);
                if (point == null || point.size() < 2) {
                    throw new IllegalArgumentException("区域多边形顶点格式应为 [lon, lat]");
                }
                Double lon = point.get(0);
                Double lat = point.get(1);
                if (lon == null || lat == null || !Double.isFinite(lon) || !Double.isFinite(lat)) {
                    throw new IllegalArgumentException("区域多边形含非法坐标");
                }
                points[i] = new double[] {lon, lat};
            }
            rings.add(points);
        }
        return rings;
    }

    private List<Map<String, Object>> inScope(List<Map<String, Object>> rows, PolygonScope scope) {
        if (scope == null) {
            return rows;
        }
        List<Map<String, Object>> out = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            double[] point = representativePoint(row);
            if (point == null) {
                continue;
            }
            if (scope.contains(point[0], point[1])) {
                out.add(row);
            }
        }
        return out;
    }

    private double[] representativePoint(Map<String, Object> row) {
        Double minX = number(row.get("LL_XMIN"));
        Double minY = number(row.get("LL_YMIN"));
        Double maxX = number(row.get("LL_XMAX"));
        Double maxY = number(row.get("LL_YMAX"));
        if (minX == null || minY == null || maxX == null || maxY == null) {
            return null;
        }
        return new double[] {(minX + maxX) / 2, (minY + maxY) / 2};
    }

    private static Double number(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number num) {
            double d = num.doubleValue();
            return Double.isFinite(d) ? d : null;
        }
        String text = value.toString().trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            double d = Double.parseDouble(text);
            return Double.isFinite(d) ? d : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private JsonNode emptyCollection() {
        var node = mapper.createObjectNode();
        node.put("type", "FeatureCollection");
        node.putArray("features");
        return node;
    }

    private JsonNode read(byte[] body) {
        try {
            return mapper.readTree(body);
        } catch (Exception e) {
            throw new IllegalStateException("属性查询：图层响应不是合法 JSON", e);
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String trim(String value) {
        return blank(value) ? null : value.trim();
    }
}
