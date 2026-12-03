package com.l3water.domain.asset;

import com.l3water.domain.geo.GeoExtent;

public record Pipe(
        String id,
        String material,
        String diameter,
        String road,
        String status,
        String startPoint,
        String endPoint,
        Double length,
        Double startDepth,
        Double endDepth,
        Double startHeight,
        Double endHeight,
        GeoExtent extent,
        String geometry) {

    public boolean hasGeometry() {
        return geometry != null && !geometry.isBlank();
    }

    public Double depthDrop() {
        if (startDepth == null || endDepth == null) {
            return null;
        }
        return endDepth - startDepth;
    }
}
