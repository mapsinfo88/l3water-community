package com.l3water.gis.layer;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonEncoding;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class GisLayerService {

    private static final Logger log = LoggerFactory.getLogger(GisLayerService.class);

    private static final String[] LINE_KEYS = {
        "OBJECTID", "MATERIAL", "D_S", "ROAD", "STATUS", "S_POINT", "E_POINT", "LLENGTH",
        "S_DEEP", "E_DEEP", "S_H", "E_H"};

    private static final String[] POINT_KEYS = {
        "OBJECTID", "SCODE", "FEATURE", "PNO", "MATERIAL", "SPEC", "DEEP", "ROAD", "ONOFF", "STAURS",
        "EXP_NO"};

    public record Layer(byte[] body, int count, String cache) {
    }

    private static final class Snapshot {
        final byte[] body;
        final int count;
        final long at;

        Snapshot(byte[] body, int count) {
            this.body = body;
            this.count = count;
            this.at = System.currentTimeMillis();
        }
    }

    private final GisQueryPort query;
    private final ObjectMapper mapper = new ObjectMapper();
    private final long ttlMs;

    private volatile Snapshot lineSnap;
    private volatile Snapshot pointSnap;

    public GisLayerService(GisQueryPort query, @Value("${gis.layer.cache-ttl-ms:600000}") long ttlMs) {
        this.query = query;
        this.ttlMs = ttlMs;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        CompletableFuture.runAsync(() -> {
            try {
                long t0 = System.currentTimeMillis();
                get(true, null, null);
                get(false, null, null);
                log.info("GIS 图层缓存预热完成，耗时 {} ms", System.currentTimeMillis() - t0);
            } catch (Exception e) {
                log.warn("GIS 图层缓存预热失败（后续请求仍按需构建）：{}", e.getMessage());
            }
        });
    }

    public Layer lines(double[] bbox) {
        return get(true, bbox, null);
    }

    public Layer lines(double[] bbox, String road) {
        return get(true, bbox, road);
    }

    public Layer points(double[] bbox) {
        return get(false, bbox, null);
    }

    public Layer points(double[] bbox, String road) {
        return get(false, bbox, road);
    }

    public Layer linesByAddress(double[] bbox, String address) {
        return build(true, bbox, requireKeyword(address), true);
    }

    public Layer pointsByAddress(double[] bbox, String address) {
        return build(false, bbox, requireKeyword(address), true);
    }

    private String requireKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            throw new IllegalArgumentException("地址关键词不能为空");
        }
        return keyword.trim();
    }

    private Layer get(boolean line, double[] bbox, String road) {
        boolean filtered = bbox != null || (road != null && !road.isBlank());
        if (filtered) {

            Layer fresh = build(line, bbox, road, false);
            return new Layer(fresh.body, fresh.count, "bypass");
        }
        Snapshot snap = line ? lineSnap : pointSnap;
        if (snap != null && System.currentTimeMillis() - snap.at < ttlMs) {
            return new Layer(snap.body, snap.count, "hit");
        }

        synchronized (this) {
            snap = line ? lineSnap : pointSnap;
            if (snap != null && System.currentTimeMillis() - snap.at < ttlMs) {
                return new Layer(snap.body, snap.count, "hit");
            }
            Layer built = build(line, null, null, false);
            Snapshot fresh = new Snapshot(built.body, built.count);
            if (line) {
                lineSnap = fresh;
            } else {
                pointSnap = fresh;
            }
            return new Layer(fresh.body, fresh.count, "miss");
        }
    }

    private Layer build(boolean line, double[] bbox, String keyword, boolean byAddress) {
        long t0 = System.currentTimeMillis();
        List<Map<String, Object>> rows;
        if (byAddress) {
            rows = line ? query.linesByAddress(bbox, keyword) : query.pointsByAddress(bbox, keyword);
        } else {
            rows = line ? query.lines(bbox, keyword) : query.points(bbox, keyword);
        }
        String scope = keyword != null && !keyword.isBlank()
                ? (byAddress ? "按地址" : "按道路") + (bbox != null ? "+视口" : "")
                : (bbox != null ? "视口" : "全量");
        Layer layer = render(line, rows, scope);
        log.info("{} GeoJSON 输出 {} 条（查库 {} 行，耗时 {} ms，{}）",
                line ? "管段" : "节点", layer.count(), rows.size(),
                System.currentTimeMillis() - t0, scope);
        return layer;
    }

    public Layer linesOf(List<Map<String, Object>> rows) {
        return render(true, rows, "属性过滤");
    }

    public Layer pointsOf(List<Map<String, Object>> rows) {
        return render(false, rows, "属性过滤");
    }

    private Layer render(boolean line, List<Map<String, Object>> rows, String scope) {
        String[] keys = line ? LINE_KEYS : POINT_KEYS;

        ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 23);
        int n = 0;
        try (JsonGenerator g = mapper.getFactory().createGenerator(out, JsonEncoding.UTF8)) {
            g.writeStartObject();
            g.writeStringField("type", "FeatureCollection");
            g.writeArrayFieldStart("features");
            for (Map<String, Object> row : rows) {
                String geom = geometryText(row.get("GEOM_LL"));
                if (geom == null) {
                    continue;
                }
                g.writeStartObject();
                g.writeStringField("type", "Feature");

                g.writeFieldName("geometry");
                g.writeRawValue(geom);
                g.writeObjectFieldStart("properties");
                for (String k : keys) {
                    writeValue(g, k, row.get(k));
                }
                g.writeEndObject();
                g.writeEndObject();
                n++;
            }
            g.writeEndArray();
            g.writeEndObject();
        } catch (Exception e) {
            throw new IllegalStateException("构建 GeoJSON 失败：" + e.getMessage(), e);
        }
        boolean full = "全量".equals(scope);
        return new Layer(out.toByteArray(), n, full ? "miss" : "bypass");
    }

    private String geometryText(Object geomLl) {
        if (geomLl == null) {
            return null;
        }
        String text = geomLl.toString().trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            mapper.readTree(text);
        } catch (Exception e) {

            return null;
        }
        return text;
    }

    private void writeValue(JsonGenerator g, String key, Object value) throws java.io.IOException {
        if (value == null) {
            g.writeNullField(key);
        } else if (value instanceof Number num) {

            g.writeFieldName(key);
            g.writeNumber(num.toString());
        } else if (value instanceof Boolean b) {
            g.writeBooleanField(key, b);
        } else {
            g.writeStringField(key, String.valueOf(value));
        }
    }
}
