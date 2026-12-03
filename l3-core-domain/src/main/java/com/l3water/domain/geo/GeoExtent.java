package com.l3water.domain.geo;

public record GeoExtent(double minLon, double minLat, double maxLon, double maxLat) {

    public static GeoExtent ofNullable(Double minLon, Double minLat, Double maxLon, Double maxLat) {
        if (minLon == null || minLat == null || maxLon == null || maxLat == null) {
            return null;
        }
        return new GeoExtent(minLon, minLat, maxLon, maxLat);
    }

    public boolean contains(GeoPoint point) {
        if (point == null) {
            return false;
        }
        return point.lon() >= minLon
                && point.lon() <= maxLon
                && point.lat() >= minLat
                && point.lat() <= maxLat;
    }

    public double width() {
        return maxLon - minLon;
    }

    public double height() {
        return maxLat - minLat;
    }
}
