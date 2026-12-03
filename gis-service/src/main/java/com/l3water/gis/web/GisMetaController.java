package com.l3water.gis.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class GisMetaController {

    private static final List<String> ROUTES = List.of(
            "/gis/pipeLines",
            "/gis/pipePoints",
            "/gis/valves",
            "/gis/valves/{objectid}/state",
            "/gis/query/byRoad",
            "/gis/query/byAttribute",
            "/gis/stats/pipes",
            "/gis/stats/facets",
            "/gis/analysis/plans",
            "/gis/analysis/plans/{name}");

    private final long ttlMs;

    public GisMetaController(@Value("${gis.layer.cache-ttl-ms:600000}") long ttlMs) {
        this.ttlMs = ttlMs;
    }

    @RequestMapping({"/gis/_routes", "/gis/_routes.do", "/gis/_routes.mvc"})
    public Map<String, Object> routes() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", "gis-service");
        data.put("routeCount", ROUTES.size());
        data.put("businessCount", ROUTES.size());
        data.put("wire",
                "图层：裸 GeoJSON FeatureCollection（无 result/code 包络，第 7 种形态）；"
                        + "阀门列表与写入、query/byRoad、query/byAttribute、stats/*、analysis/plans/*：{code,msg,data} 包络");
        data.put("routes", new ArrayList<>(ROUTES));
        data.put("datasource", "sde（独立库 + 独立账号，不是 sjspipe）");
        data.put("tables", List.of("sde.jspoint 节点", "sde.jsline 管段", "sde.gis_valve_plan 预案（B5 新建）"));
        data.put("geometrySource", "GEOM_LL 字段内已存好的 WGS84 GeoJSON，不做坐标转换");
        data.put("cacheTtlMs", ttlMs);
        data.put("bboxParams", List.of("minX", "minY", "maxX", "maxY"));
        data.put("notMigrated", List.of(
                "老 ArcGIS Server 图层（legacy-arcgis-a.internal:6080 / legacy-arcgis-b.internal:6088）已下线，不复刻；"
                        + "老系统当年就是用这两条替代它的"));
        return CodeEnvelope.success(data).toMap();
    }
}
