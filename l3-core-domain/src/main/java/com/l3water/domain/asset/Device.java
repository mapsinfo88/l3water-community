package com.l3water.domain.asset;

import com.l3water.domain.geo.GeoExtent;

public record Device(
        String id,
        String pointType,
        String feature,
        String number,
        String material,
        String spec,
        String depth,
        String road,
        String onOff,
        String status,
        String expNo,
        GeoExtent extent,
        String geometry) {

    public boolean hasGeometry() {
        return geometry != null && !geometry.isBlank();
    }
}
