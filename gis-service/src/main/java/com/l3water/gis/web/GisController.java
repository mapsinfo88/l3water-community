package com.l3water.gis.web;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.gis.layer.GisLayerService;

@RestController
public class GisController {

    private final GisLayerService layers;

    public GisController(GisLayerService layers) {
        this.layers = layers;
    }

    @GetMapping({"/gis/pipeLines", "/gis/pipeLines.do", "/gis/pipeLines.mvc"})
    public ResponseEntity<byte[]> pipeLines(HttpServletRequest req) {
        return render(layers.lines(bbox(req), req.getParameter("road")));
    }

    @GetMapping({"/gis/pipePoints", "/gis/pipePoints.do", "/gis/pipePoints.mvc"})
    public ResponseEntity<byte[]> pipePoints(HttpServletRequest req) {
        return render(layers.points(bbox(req), req.getParameter("road")));
    }

    private ResponseEntity<byte[]> render(GisLayerService.Layer layer) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)

                .header("X-L3-Cache", layer.cache())
                .header("X-L3-Features", String.valueOf(layer.count()))
                .body(layer.body());
    }

    static double[] bbox(HttpServletRequest req) {
        String[] names = {"minX", "minY", "maxX", "maxY"};
        double[] v = new double[4];
        for (int i = 0; i < names.length; i++) {
            String raw = req.getParameter(names[i]);
            if (raw == null || raw.trim().isEmpty()) {
                return null;
            }
            try {
                double d = Double.parseDouble(raw.trim());
                if (!Double.isFinite(d)) {
                    return null;
                }
                v[i] = d;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return v;
    }
}
