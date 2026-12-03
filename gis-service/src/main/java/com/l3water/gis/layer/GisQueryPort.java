package com.l3water.gis.layer;

import java.util.List;
import java.util.Map;

public interface GisQueryPort {

    List<Map<String, Object>> lines(double[] bbox);

    List<Map<String, Object>> lines(double[] bbox, String road);

    List<Map<String, Object>> points(double[] bbox);

    List<Map<String, Object>> points(double[] bbox, String road);

    List<Map<String, Object>> linesByAddress(double[] bbox, String address);

    List<Map<String, Object>> pointsByAddress(double[] bbox, String address);

    RoadExtent resolveRoadExtent(String keyword);

    record RoadExtent(double minX, double minY, double maxX, double maxY,
                      String source, int lineCount, int pointCount, String name) {

        public static final RoadExtent NONE = new RoadExtent(0, 0, 0, 0, "none", 0, 0, "");

        public boolean present() {
            return !"none".equals(source) && maxX >= minX && maxY >= minY;
        }

        public double[] bbox() {
            return new double[] {minX, minY, maxX, maxY};
        }

        private static final double KM_PER_DEGREE_LAT = 111.32;

        public RoadExtent bufferKm(double km) {
            if (!Double.isFinite(km) || km <= 0) {
                return this;
            }
            double lat = (minY + maxY) / 2;
            double dLat = km / KM_PER_DEGREE_LAT;
            double cos = Math.cos(Math.toRadians(Math.max(-85.0, Math.min(85.0, lat))));
            double dLon = cos < 1e-6 ? dLat : km / (KM_PER_DEGREE_LAT * cos);
            return new RoadExtent(minX - dLon, minY - dLat, maxX + dLon, maxY + dLat,
                    source, lineCount, pointCount, name);
        }
    }

    record LineFilter(String material, String status, Double minDiameter, Double maxDiameter,
            String keyword, double[] bbox, int limit) {
    }

    record PointFilter(String material, String pointType, String feature, String onoff,
            String keyword, double[] bbox, int limit) {
    }

    default List<Map<String, Object>> linesByFilter(LineFilter filter) {
        throw new UnsupportedOperationException("linesByFilter 未实现");
    }

    default List<Map<String, Object>> pointsByFilter(PointFilter filter) {
        throw new UnsupportedOperationException("pointsByFilter 未实现");
    }

    record StatRows(List<Map<String, Object>> lines, List<Map<String, Object>> points) {

        public static final StatRows EMPTY = new StatRows(List.of(), List.of());
    }

    default StatRows statRows(double[] bbox) {
        throw new UnsupportedOperationException("statRows 未实现");
    }

    ValvePage valves(String pno, String material, String spec, int pageNo, int pageSize);

    int updateValveOnOff(long objectId, String onoff);

    record ValvePage(List<Map<String, Object>> dataList, int pageNo, int pageSize, long total, long pages) {
    }
}
