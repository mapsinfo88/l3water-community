package com.l3water.gis.web;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.gis.layer.GisRoadQueryService;

@RestController
public class GisRoadQueryController {

    private final GisRoadQueryService service;

    public GisRoadQueryController(GisRoadQueryService service) {
        this.service = service;
    }

    @GetMapping({
        "/gis/query/byRoad",
        "/gis/query/byRoad.do",
        "/gis/query/byRoad.mvc"
    })
    public Map<String, Object> byRoad(HttpServletRequest req) {
        String raw = req.getParameter("road");
        String road = raw == null ? "" : raw.trim();
        if (road.isEmpty()) {

            return CodeEnvelope.failed("道路名不能为空").toMap();
        }
        if (road.length() > GisRoadQueryService.MAX_ROAD_LENGTH) {
            return CodeEnvelope.failed("道路名过长（最多 "
                    + GisRoadQueryService.MAX_ROAD_LENGTH + " 字）").toMap();
        }
        double bufferKm;
        String rawBuffer = req.getParameter("bufferKm");
        if (rawBuffer == null || rawBuffer.isBlank()) {
            bufferKm = GisRoadQueryService.DEFAULT_BUFFER_KM;
        } else {
            try {
                bufferKm = Double.parseDouble(rawBuffer.trim());
            } catch (NumberFormatException e) {
                return CodeEnvelope.failed("缓冲范围必须是数字（单位 km）").toMap();
            }

            if (!Double.isFinite(bufferKm)
                    || bufferKm < 0
                    || bufferKm > GisRoadQueryService.MAX_BUFFER_KM) {
                return CodeEnvelope.failed("缓冲范围应在 0 ~ "
                        + GisRoadQueryService.MAX_BUFFER_KM + " km 之间").toMap();
            }
        }
        return CodeEnvelope.success(service.query(road, bufferKm)).toMap();
    }
}
