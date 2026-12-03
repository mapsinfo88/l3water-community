package com.l3water.domain.geo;

public record GeoPoint(double lon, double lat) {

    public static GeoPoint ofNullable(Double lon, Double lat) {
        return (lon == null || lat == null) ? null : new GeoPoint(lon, lat);
    }

    public boolean isPlausible() {
        if (lon == 0.0 && lat == 0.0) {
            return false;
        }
        return lon >= -180.0 && lon <= 180.0 && lat >= -90.0 && lat <= 90.0;
    }
}
