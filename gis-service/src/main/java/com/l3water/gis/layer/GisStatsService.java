package com.l3water.gis.layer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.l3water.gis.layer.GisQueryPort.StatRows;

@Service
public class GisStatsService {

    public static final int ADDRESS_TOP = 15;

    public static final int FEATURE_TOP = 15;

    private static final long FACET_TTL_MS = 300_000L;

    private static final String UNKNOWN = "（未标注）";
    private static final String UNKNOWN_ADDRESS = "（未标注地址）";

    private final GisQueryPort query;
    private final long facetTtlMs;

    private volatile FacetSnapshot facetSnap;

    public GisStatsService(GisQueryPort query,
            @Value("${gis.stats.facet-ttl-ms:300000}") long facetTtlMs) {
        this.query = query;
        this.facetTtlMs = facetTtlMs;
    }

    private record FacetSnapshot(Map<String, Object> facets, long at) {
    }

    public Map<String, Object> stats(List<double[][]> rings, double[] bbox) {
        PolygonScope scope = PolygonScope.of(rings);

        double[] sqlBox = scope != null ? scope.bbox() : bbox;
        StatRows rows = query.statRows(sqlBox);

        List<Map<String, Object>> lines = inScope(rows.lines(), scope, sqlBox);
        List<Map<String, Object>> points = inScope(rows.points(), scope, sqlBox);

        Accumulator acc = new Accumulator();
        for (Map<String, Object> row : lines) {
            acc.addLine(row);
        }
        for (Map<String, Object> row : points) {
            acc.addPoint(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        String scopeType = scope != null ? "polygon" : bbox != null ? "bbox" : "all";
        data.put("scope", scopeType);
        data.put("scopeBBox", boxMap(sqlBox));
        data.put("scopeNote", scopeNote(scopeType));
        data.put("totals", acc.totals());
        data.put("byMaterial", acc.byMaterial());
        data.put("byDiameter", acc.byDiameter());
        data.put("byStatus", acc.byStatus());
        data.put("byAddress", acc.byAddress());
        data.put("byAddressOmitted", Math.max(0, acc.addressDistinct() - ADDRESS_TOP));
        data.put("byPointType", acc.byPointType());
        data.put("byPointFeature", acc.byPointFeature());
        data.put("facets", facetsOf(lines, points));
        return data;
    }

    public Map<String, Object> facets() {
        long now = System.currentTimeMillis();
        FacetSnapshot snapshot = facetSnap;
        if (snapshot != null && now - snapshot.at() < facetTtlMs) {
            return snapshot.facets();
        }
        StatRows rows = query.statRows(null);
        Map<String, Object> facets = facetsOf(rows.lines(), rows.points());
        facetSnap = new FacetSnapshot(facets, now);
        return facets;
    }

    private Map<String, Object> facetsOf(List<Map<String, Object>> lines,
            List<Map<String, Object>> points) {
        Set<String> materials = new LinkedHashSet<>();
        Set<String> statuses = new LinkedHashSet<>();
        Set<String> pointTypes = new LinkedHashSet<>();
        Set<String> features = new LinkedHashSet<>();
        Set<String> onoffs = new LinkedHashSet<>();
        Set<Integer> diameters = new java.util.TreeSet<>();
        for (Map<String, Object> row : lines) {
            addText(materials, row.get("MATERIAL"));
            addText(statuses, row.get("STATUS"));
            Double diameter = number(row.get("D_S"));
            if (diameter != null && diameter > 0 && diameter <= 10000) {
                diameters.add((int) Math.round(diameter));
            }
        }
        for (Map<String, Object> row : points) {
            addText(materials, row.get("MATERIAL"));
            addText(pointTypes, row.get("SCODE"));
            addText(features, row.get("FEATURE"));

            addText(onoffs, row.get("ONOFF"));
        }
        Map<String, Object> facets = new LinkedHashMap<>();
        facets.put("materials", new ArrayList<>(materials));
        facets.put("statuses", new ArrayList<>(statuses));
        facets.put("pointTypes", new ArrayList<>(pointTypes));
        facets.put("features", new ArrayList<>(features));
        facets.put("onoffs", new ArrayList<>(onoffs));
        facets.put("diameters", new ArrayList<>(diameters));
        facets.put("lineCount", lines.size());
        facets.put("pointCount", points.size());
        return facets;
    }

    private void addText(Set<String> target, Object value) {
        String text = value == null ? "" : value.toString().trim();
        if (!text.isEmpty()) {
            target.add(text);
        }
    }

    private List<Map<String, Object>> inScope(List<Map<String, Object>> rows,
            PolygonScope scope, double[] bbox) {
        if (scope == null && bbox == null) {
            return rows;
        }
        List<Map<String, Object>> out = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            double[] point = representativePoint(row);
            if (point == null) {
                continue;
            }
            if (scope != null) {
                if (scope.contains(point[0], point[1])) {
                    out.add(row);
                }
                continue;
            }
            if (point[0] >= bbox[0] && point[0] <= bbox[2]
                    && point[1] >= bbox[1] && point[1] <= bbox[3]) {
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

    private String scopeNote(String scopeType) {
        if ("polygon".equals(scopeType)) {
            return "区域口径：管段按包围盒中心、管点按自身坐标归属；跨边界管段不按长度切分。";
        }
        if ("bbox".equals(scopeType)) {
            return "视野口径：只统计当前地图视野矩形内的要素。";
        }
        return "全网口径：不限区域，覆盖 sde 库中全部可解析要素。";
    }

    private Map<String, Object> boxMap(double[] box) {
        if (box == null) {
            return null;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("minX", FeatureSupport.round6(box[0]));
        map.put("minY", FeatureSupport.round6(box[1]));
        map.put("maxX", FeatureSupport.round6(box[2]));
        map.put("maxY", FeatureSupport.round6(box[3]));
        return map;
    }

    static Double number(Object value) {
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

    static String text(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    private static final class PipeBucket {
        final String key;
        int lineCount;
        int pointCount;
        double length;

        PipeBucket(String key) {
            this.key = key;
        }
    }

    private static final class PointBucket {
        final String key;
        int count;

        PointBucket(String key) {
            this.key = key;
        }
    }

    private final class Accumulator {

        final Map<String, PipeBucket> material = new LinkedHashMap<>();
        final Map<String, PipeBucket> diameter = new LinkedHashMap<>();
        final Map<String, PipeBucket> status = new LinkedHashMap<>();
        final Map<String, PipeBucket> address = new LinkedHashMap<>();
        final Map<String, PointBucket> pointType = new LinkedHashMap<>();
        final Map<String, PointBucket> pointFeature = new LinkedHashMap<>();

        int lineCount;
        int pointCount;
        int valveCount;
        int addressDistinct;
        double totalLength;

        void addLine(Map<String, Object> row) {
            String materialKey = orUnknown(text(row.get("MATERIAL")));
            double length = lengthOf(row.get("LLENGTH"));
            lineCount += 1;
            totalLength += length;
            pipe(material, materialKey).lineCount += 1;
            pipe(material, materialKey).length += length;
            pipe(diameter, diameterKey(row.get("D_S"))).lineCount += 1;
            pipe(diameter, diameterKey(row.get("D_S"))).length += length;
            pipe(status, orUnknown(text(row.get("STATUS")))).lineCount += 1;
            pipe(status, orUnknown(text(row.get("STATUS")))).length += length;
            String addressKey = orUnknownAddress(text(row.get("ADDRESS")));
            pipe(address, addressKey).lineCount += 1;
            pipe(address, addressKey).length += length;
        }

        void addPoint(Map<String, Object> row) {
            pointCount += 1;
            String scode = orUnknown(text(row.get("SCODE")));
            if ("阀门".equals(scode)) {
                valveCount += 1;
            }
            pointBucket(pointType, scode).count += 1;
            pointBucket(pointFeature, orUnknown(text(row.get("FEATURE")))).count += 1;

            pipe(material, orUnknown(text(row.get("MATERIAL")))).pointCount += 1;
            pipe(address, orUnknownAddress(text(row.get("ADDRESS")))).pointCount += 1;
        }

        Map<String, Object> totals() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("lineCount", lineCount);
            map.put("pointCount", pointCount);
            map.put("valveCount", valveCount);
            map.put("totalLength", FeatureSupport.round2(totalLength));
            map.put("avgLength", lineCount == 0
                    ? 0
                    : FeatureSupport.round2(totalLength / lineCount));
            map.put("materialCount", material.size());
            map.put("addressCount", addressDistinct());
            return map;
        }

        int addressDistinct() {
            int n = 0;
            for (String key : address.keySet()) {
                if (!UNKNOWN_ADDRESS.equals(key)) {
                    n += 1;
                }
            }
            addressDistinct = n;
            return n;
        }

        List<Map<String, Object>> byMaterial() {
            List<Map<String, Object>> rows = new ArrayList<>();
            List<PipeBucket> buckets = new ArrayList<>(material.values());
            buckets.sort(Comparator.comparingDouble((PipeBucket b) -> b.length).reversed()
                    .thenComparing(b -> b.key));
            for (PipeBucket bucket : buckets) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("key", bucket.key);
                row.put("lineCount", bucket.lineCount);
                row.put("pointCount", bucket.pointCount);
                row.put("length", FeatureSupport.round2(bucket.length));
                row.put("share", share(bucket.length, totalLength));
                rows.add(row);
            }
            return rows;
        }

        List<Map<String, Object>> byDiameter() {
            List<PipeBucket> buckets = new ArrayList<>(diameter.values());

            buckets.sort(Comparator.comparingDouble((PipeBucket b) -> diameterValue(b.key))
                    .thenComparing(b -> b.key));
            List<Map<String, Object>> rows = new ArrayList<>();
            for (PipeBucket bucket : buckets) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("key", bucket.key);
                row.put("lineCount", bucket.lineCount);
                row.put("length", FeatureSupport.round2(bucket.length));
                row.put("share", share(bucket.length, totalLength));
                rows.add(row);
            }
            return rows;
        }

        List<Map<String, Object>> byStatus() {
            List<Map<String, Object>> rows = new ArrayList<>();
            List<PipeBucket> buckets = new ArrayList<>(status.values());
            buckets.sort(Comparator.comparingDouble((PipeBucket b) -> b.length).reversed());
            for (PipeBucket bucket : buckets) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("key", bucket.key);
                row.put("lineCount", bucket.lineCount);
                row.put("length", FeatureSupport.round2(bucket.length));
                row.put("share", share(bucket.length, totalLength));
                rows.add(row);
            }
            return rows;
        }

        List<Map<String, Object>> byAddress() {
            List<PipeBucket> buckets = new ArrayList<>(address.values());
            buckets.sort(Comparator.comparingDouble((PipeBucket b) -> b.length).reversed()
                    .thenComparing(b -> b.key));
            List<Map<String, Object>> rows = new ArrayList<>();
            PipeBucket unknown = null;
            for (PipeBucket bucket : buckets) {
                if (UNKNOWN_ADDRESS.equals(bucket.key)) {
                    unknown = bucket;
                    continue;
                }
                if (rows.size() >= ADDRESS_TOP) {
                    continue;
                }
                rows.add(addressRow(bucket));
            }
            if (unknown != null && unknown.lineCount + unknown.pointCount > 0) {
                rows.add(addressRow(unknown));
            }
            return rows;
        }

        private Map<String, Object> addressRow(PipeBucket bucket) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("key", bucket.key);
            row.put("lineCount", bucket.lineCount);
            row.put("pointCount", bucket.pointCount);
            row.put("length", FeatureSupport.round2(bucket.length));
            row.put("share", share(bucket.length, totalLength));
            return row;
        }

        List<Map<String, Object>> byPointType() {
            return pointRows(pointType, pointCount);
        }

        List<Map<String, Object>> byPointFeature() {
            List<Map<String, Object>> rows = pointRows(pointFeature, pointCount);
            return rows.size() > FEATURE_TOP ? rows.subList(0, FEATURE_TOP) : rows;
        }

        private List<Map<String, Object>> pointRows(Map<String, PointBucket> buckets, int total) {
            List<PointBucket> sorted = new ArrayList<>(buckets.values());
            sorted.sort(Comparator.comparingInt((PointBucket b) -> b.count).reversed()
                    .thenComparing(b -> b.key));
            List<Map<String, Object>> rows = new ArrayList<>();
            for (PointBucket bucket : sorted) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("key", bucket.key);
                row.put("count", bucket.count);
                row.put("share", share(bucket.count, total));
                rows.add(row);
            }
            return rows;
        }

        private PipeBucket pipe(Map<String, PipeBucket> target, String key) {
            return target.computeIfAbsent(key, PipeBucket::new);
        }

        private PointBucket pointBucket(Map<String, PointBucket> target, String key) {
            return target.computeIfAbsent(key, PointBucket::new);
        }
    }

    private static String orUnknown(String value) {
        return value.isEmpty() ? UNKNOWN : value;
    }

    private static String orUnknownAddress(String value) {
        return value.isEmpty() ? UNKNOWN_ADDRESS : value;
    }

    private static String diameterKey(Object value) {
        String text = text(value);
        if (text.isEmpty()) {
            return UNKNOWN;
        }

        Double number = number(value);
        if (number != null && number > 0) {
            double rounded = Math.rint(number);
            return Math.abs(number - rounded) < 1e-9
                    ? String.valueOf((long) rounded)
                    : String.valueOf(number);
        }
        return text;
    }

    private static double diameterValue(String key) {
        Double value = number(key);
        return value == null ? Double.MAX_VALUE : value;
    }

    private static double lengthOf(Object value) {
        Double number = number(value);
        return number != null && number > 0 ? number : 0;
    }

    private static double share(double part, double total) {
        if (!(total > 0)) {
            return 0;
        }
        return Math.round(part / total * 1000) / 1000.0;
    }
}
