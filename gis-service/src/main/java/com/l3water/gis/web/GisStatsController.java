package com.l3water.gis.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.gis.layer.GisStatsService;

@RestController
public class GisStatsController {

    private final GisStatsService service;

    public GisStatsController(GisStatsService service) {
        this.service = service;
    }

    public record StatsRequest(List<List<List<Double>>> rings, List<Double> bbox) {
    }

    @PostMapping({
        "/gis/stats/pipes",
        "/gis/stats/pipes.do",
        "/gis/stats/pipes.mvc"
    })
    public Map<String, Object> pipes(@RequestBody(required = false) StatsRequest body) {
        try {
            StatsRequest request = body == null ? new StatsRequest(null, null) : body;
            return CodeEnvelope.success(
                    service.stats(rings(request.rings()), box(request.bbox()))).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @GetMapping({"/gis/stats/facets", "/gis/stats/facets.do", "/gis/stats/facets.mvc"})
    public Map<String, Object> facets() {
        return CodeEnvelope.success(service.facets()).toMap();
    }

    private List<double[][]> rings(List<List<List<Double>>> raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        List<double[][]> rings = new ArrayList<>();
        for (List<List<Double>> ring : raw) {
            if (ring == null) {
                throw new IllegalArgumentException("区域多边形含空环");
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

    private double[] box(List<Double> raw) {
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
}
