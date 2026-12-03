package com.l3water.gis.layer;

import java.util.List;

final class PolygonScope {

    static final int MAX_RING_POINTS = 20000;
    static final int MAX_RINGS = 8;

    private final List<double[][]> rings;

    private PolygonScope(List<double[][]> rings) {
        this.rings = rings;
    }

    static PolygonScope of(List<double[][]> rings) {
        if (rings == null || rings.isEmpty()) {
            return null;
        }
        if (rings.size() > MAX_RINGS) {
            throw new IllegalArgumentException("区域环数过多（最多 " + MAX_RINGS + " 个）");
        }
        for (double[][] ring : rings) {
            if (ring == null || ring.length < 3) {
                throw new IllegalArgumentException("区域多边形至少需要 3 个顶点");
            }
            if (ring.length > MAX_RING_POINTS) {
                throw new IllegalArgumentException("区域多边形顶点过多（最多 " + MAX_RING_POINTS + " 个）");
            }
            for (double[] point : ring) {
                if (point == null || point.length < 2
                        || !Double.isFinite(point[0]) || !Double.isFinite(point[1])) {
                    throw new IllegalArgumentException("区域多边形含非法坐标");
                }
            }
        }
        return new PolygonScope(rings);
    }

    boolean contains(double x, double y) {
        if (!inRing(rings.get(0), x, y)) {
            return false;
        }
        for (int i = 1; i < rings.size(); i++) {
            if (inRing(rings.get(i), x, y)) {
                return false;
            }
        }
        return true;
    }

    private static boolean inRing(double[][] ring, double x, double y) {
        boolean inside = false;
        for (int i = 0, j = ring.length - 1; i < ring.length; j = i++) {
            double xi = ring[i][0];
            double yi = ring[i][1];
            double xj = ring[j][0];
            double yj = ring[j][1];

            boolean crosses = (yi > y) != (yj > y);
            if (crosses && x < (xj - xi) * (y - yi) / (yj - yi) + xi) {
                inside = !inside;
            }
        }
        return inside;
    }

    double[] bbox() {
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        for (double[][] ring : rings) {
            for (double[] point : ring) {
                minX = Math.min(minX, point[0]);
                minY = Math.min(minY, point[1]);
                maxX = Math.max(maxX, point[0]);
                maxY = Math.max(maxY, point[1]);
            }
        }
        return new double[] {minX, minY, maxX, maxY};
    }
}
