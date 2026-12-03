package com.l3water.gis.layer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.l3water.gis.layer.GisQueryPort.RoadExtent;

@Service
public class GisRoadQueryService {

    private static final String UNKNOWN_ROAD = "（未标注道路）";

    public static final int MAX_ROAD_LENGTH = 100;

    public static final double DEFAULT_BUFFER_KM = 0.025;

    public static final double MAX_BUFFER_KM = 5.0;

    private static final int EXTENT_CACHE_MAX = 128;

    private final GisLayerService layers;
    private final GisQueryPort query;
    private final long extentTtlMs;
    private final ObjectMapper mapper = new ObjectMapper();

    private final Map<String, CachedExtent> extentCache = new ConcurrentHashMap<>();

    public GisRoadQueryService(GisLayerService layers, GisQueryPort query,
            @Value("${gis.road-query.extent-ttl-ms:600000}") long extentTtlMs) {
        this.layers = layers;
        this.query = query;
        this.extentTtlMs = extentTtlMs;
    }

    private record CachedExtent(RoadExtent extent, long at) {
    }

    private record Resolved(RoadExtent extent, boolean cached) {
    }

    public Map<String, Object> query(String road) {
        return query(road, DEFAULT_BUFFER_KM);
    }

    public Map<String, Object> query(String road, double bufferKm) {
        Resolved resolved = extentFor(road);
        RoadExtent extent = resolved.extent();
        double buffer = Double.isFinite(bufferKm) && bufferKm > 0 ? bufferKm : 0;
        boolean bufferApplied = false;

        JsonNode lines;
        JsonNode points;
        if (!extent.present()) {
            lines = emptyCollection();
            points = emptyCollection();
        } else if ("road-layer".equals(extent.source())) {
            double[] corridor = extent.bufferKm(buffer).bbox();
            lines = read(layers.lines(corridor).body());
            points = read(layers.points(corridor).body());
            bufferApplied = true;
            if (count(lines) == 0 && count(points) == 0) {

                lines = read(layers.linesByAddress(null, road).body());
                points = read(layers.pointsByAddress(null, road).body());
                bufferApplied = false;
            }
        } else {
            lines = read(layers.linesByAddress(null, road).body());
            points = read(layers.pointsByAddress(null, road).body());
        }

        JsonNode lineFeatures = FeatureSupport.featuresOf(lines);
        JsonNode pointFeatures = FeatureSupport.featuresOf(points);

        Map<String, Group> groups = new TreeMap<>();
        double totalLength = 0;
        int valveCount = 0;

        for (JsonNode feature : lineFeatures) {
            JsonNode properties = feature.path("properties");
            Group group = groups.computeIfAbsent(groupName(properties, road), Group::new);
            group.lineCount += 1;
            double length = FeatureSupport.lengthOf(properties);
            group.length += length;
            totalLength += length;
        }
        for (JsonNode feature : pointFeatures) {
            JsonNode properties = feature.path("properties");
            Group group = groups.computeIfAbsent(groupName(properties, road), Group::new);
            group.pointCount += 1;
            if ("阀门".equals(FeatureSupport.textOf(properties.path("SCODE")))) {
                valveCount += 1;
            }
        }

        List<Map<String, Object>> roadGroups = new ArrayList<>();
        List<Group> sorted = new ArrayList<>(groups.values());
        sorted.sort(
                Comparator.comparingInt((Group g) -> g.lineCount + g.pointCount)
                        .reversed()
                        .thenComparing(g -> g.road));
        for (Group group : sorted) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("road", group.road);
            row.put("lineCount", group.lineCount);
            row.put("pointCount", group.pointCount);
            row.put("length", FeatureSupport.round2(group.length));
            roadGroups.add(row);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("lineCount", lineFeatures.size());
        summary.put("pointCount", pointFeatures.size());
        summary.put("valveCount", valveCount);
        summary.put("totalLength", FeatureSupport.round2(totalLength));
        summary.put("roadCount", roadGroups.size());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("road", road);
        data.put("bufferKm", FeatureSupport.round3(buffer));

        data.put("bufferApplied", bufferApplied);
        data.put("extent", extentMap(extent));
        data.put("extentSource", extent.source());
        data.put("extentCached", resolved.cached());
        data.put("lines", lines);
        data.put("points", points);
        data.put("roadGroups", roadGroups);
        data.put("summary", summary);
        return data;
    }

    private Resolved extentFor(String road) {
        long now = System.currentTimeMillis();
        CachedExtent cached = extentCache.get(road);
        if (cached != null && now - cached.at() < extentTtlMs) {
            return new Resolved(cached.extent(), true);
        }
        RoadExtent resolved = query.resolveRoadExtent(road);
        if (resolved.present()) {
            if (extentCache.size() >= EXTENT_CACHE_MAX) {
                evictOldest();
            }
            extentCache.put(road, new CachedExtent(resolved, now));
        }
        return new Resolved(resolved, false);
    }

    private void evictOldest() {
        String oldestKey = null;
        long oldestAt = Long.MAX_VALUE;
        for (Map.Entry<String, CachedExtent> entry : extentCache.entrySet()) {
            if (entry.getValue().at() < oldestAt) {
                oldestAt = entry.getValue().at();
                oldestKey = entry.getKey();
            }
        }
        if (oldestKey != null) {
            extentCache.remove(oldestKey);
        }
    }

    private Map<String, Object> extentMap(RoadExtent extent) {
        if (!extent.present()) {
            return null;
        }
        Map<String, Object> box = new LinkedHashMap<>();
        box.put("minX", FeatureSupport.round6(extent.minX()));
        box.put("minY", FeatureSupport.round6(extent.minY()));
        box.put("maxX", FeatureSupport.round6(extent.maxX()));
        box.put("maxY", FeatureSupport.round6(extent.maxY()));
        return box;
    }

    private static final class Group {
        final String road;
        int lineCount;
        int pointCount;
        double length;

        Group(String road) {
            this.road = road;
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
            throw new IllegalStateException("道路查询：图层响应不是合法 JSON", e);
        }
    }

    private int count(JsonNode collection) {
        return FeatureSupport.featuresOf(collection).size();
    }

    private String groupName(JsonNode properties, String keyword) {
        String road = FeatureSupport.textOf(properties.path("ROAD"));
        if (!road.isEmpty()) {
            return road;
        }
        return keyword == null || keyword.isBlank() ? UNKNOWN_ROAD : keyword;
    }

}
