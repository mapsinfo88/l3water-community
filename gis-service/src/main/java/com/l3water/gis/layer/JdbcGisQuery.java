package com.l3water.gis.layer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import com.l3water.gis.config.GisDbUrlPresentCondition;

@Component
@Conditional(GisDbUrlPresentCondition.class)
public class JdbcGisQuery implements GisQueryPort {

    private static final String BBOX = " and LL_XMIN <= ? and LL_XMAX >= ? and LL_YMIN <= ? and LL_YMAX >= ?";

    private static final String LINE_SQL = "select OBJECTID, MATERIAL, D_S, ROAD, Status as STATUS,"
            + " S_POINT, E_POINT, LLENGTH, S_DEEP, E_DEEP, S_H, E_H,"
            + " LL_XMIN, LL_YMIN, LL_XMAX, LL_YMAX, GEOM_LL from jsline"
            + " where GEOM_LL is not null and GEOM_LL <> ''";

    private static final String POINT_SQL = "select OBJECTID, SCODE, FEATURE, PNO, MATERIAL, SPEC, DEEP,"
            + " ROAD, ONOFF, STAURS, EXP_NO,"
            + " LL_XMIN, LL_YMIN, LL_XMAX, LL_YMAX, GEOM_LL from jspoint"
            + " where GEOM_LL is not null and GEOM_LL <> ''";

    private static final RowMapper<Map<String, Object>> MAPPER = (rs, n) -> {
        Map<String, Object> m = new LinkedHashMap<>();
        java.sql.ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            String label = md.getColumnLabel(i);
            if ("GEOM_LL".equalsIgnoreCase(label)) {
                label = "GEOM_LL";
            }
            m.put(label, rs.getObject(i));
        }
        return m;
    };

    private final JdbcTemplate jdbc;

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
            new com.fasterxml.jackson.databind.ObjectMapper();

    @Autowired
    public JdbcGisQuery(JdbcTemplate gisJdbcTemplate) {
        this.jdbc = gisJdbcTemplate;
    }

    @Override
    public List<Map<String, Object>> lines(double[] bbox) {

        return run(LINE_SQL, bbox, null, "ROAD");
    }

    @Override
    public List<Map<String, Object>> lines(double[] bbox, String road) {
        return run(LINE_SQL, bbox, road, "ROAD");
    }

    @Override
    public List<Map<String, Object>> points(double[] bbox) {
        return run(POINT_SQL, bbox, null, "ROAD");
    }

    @Override
    public List<Map<String, Object>> points(double[] bbox, String road) {
        return run(POINT_SQL, bbox, road, "ROAD");
    }

    @Override
    public List<Map<String, Object>> linesByAddress(double[] bbox, String address) {
        return run(LINE_SQL, bbox, address, "ADDRESS");
    }

    @Override
    public List<Map<String, Object>> pointsByAddress(double[] bbox, String address) {
        return run(POINT_SQL, bbox, address, "ADDRESS");
    }

    private static final String LINE_STAT_SQL = "select MATERIAL, D_S, STATUS, ROAD, ADDRESS, LLENGTH,"
            + " LL_XMIN, LL_YMIN, LL_XMAX, LL_YMAX from jsline"
            + " where GEOM_LL is not null and GEOM_LL <> ''";

    private static final String POINT_STAT_SQL = "select SCODE, FEATURE, MATERIAL, SPEC, ROAD, ADDRESS,"
            + " ONOFF, LL_XMIN, LL_YMIN, LL_XMAX, LL_YMAX from jspoint"
            + " where GEOM_LL is not null and GEOM_LL <> ''";

    @Override
    public List<Map<String, Object>> linesByFilter(LineFilter filter) {
        StringBuilder sql = new StringBuilder(LINE_SQL);
        List<Object> args = new ArrayList<>();
        if (notBlank(filter.material())) {
            sql.append(" and MATERIAL = ?");
            args.add(filter.material().trim());
        }
        if (notBlank(filter.status())) {
            sql.append(" and Status = ?");
            args.add(filter.status().trim());
        }

        if (filter.minDiameter() != null) {
            sql.append(" and cast(D_S as decimal(12,2)) >= ?");
            args.add(filter.minDiameter());
        }
        if (filter.maxDiameter() != null) {
            sql.append(" and cast(D_S as decimal(12,2)) <= ?");
            args.add(filter.maxDiameter());
        }
        appendKeyword(sql, args, filter.keyword());
        appendBbox(sql, args, filter.bbox());
        sql.append(" order by OBJECTID limit ?");
        args.add(filter.limit());
        return jdbc.query(sql.toString(), MAPPER, args.toArray());
    }

    @Override
    public List<Map<String, Object>> pointsByFilter(PointFilter filter) {
        StringBuilder sql = new StringBuilder(POINT_SQL);
        List<Object> args = new ArrayList<>();
        if (notBlank(filter.pointType())) {
            sql.append(" and SCODE = ?");
            args.add(filter.pointType().trim());
        }
        if (notBlank(filter.feature())) {
            sql.append(" and FEATURE = ?");
            args.add(filter.feature().trim());
        }
        if (notBlank(filter.material())) {
            sql.append(" and MATERIAL = ?");
            args.add(filter.material().trim());
        }
        if (notBlank(filter.onoff())) {
            sql.append(" and ONOFF = ?");
            args.add(filter.onoff().trim());
        }
        appendKeyword(sql, args, filter.keyword());
        appendBbox(sql, args, filter.bbox());
        sql.append(" order by OBJECTID limit ?");
        args.add(filter.limit());
        return jdbc.query(sql.toString(), MAPPER, args.toArray());
    }

    @Override
    public StatRows statRows(double[] bbox) {
        return new StatRows(runStat(LINE_STAT_SQL, bbox), runStat(POINT_STAT_SQL, bbox));
    }

    private List<Map<String, Object>> runStat(String base, double[] bbox) {
        StringBuilder sql = new StringBuilder(base);
        List<Object> args = new ArrayList<>();
        appendBbox(sql, args, bbox);

        return jdbc.query(sql.toString(), MAPPER, args.toArray());
    }

    private void appendKeyword(StringBuilder sql, List<Object> args, String keyword) {
        if (!notBlank(keyword)) {
            return;
        }
        sql.append(" and (ROAD like ? or ADDRESS like ?)");
        String like = "%" + keyword.trim() + "%";
        args.add(like);
        args.add(like);
    }

    private void appendBbox(StringBuilder sql, List<Object> args, double[] bbox) {
        if (bbox == null) {
            return;
        }
        sql.append(BBOX);
        args.add(bbox[2]);
        args.add(bbox[0]);
        args.add(bbox[3]);
        args.add(bbox[1]);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static final String[] ROAD_LAYERS = {
        "gis_qita_daolu", "gis_xiangzhen_cundao", "gis_shengdao", "gis_chengshi_kuaisu",
        "gis_guodao", "gis_xiandao", "gis_gaosu"};

    private static final int ROAD_LAYER_ROW_LIMIT = 200;

    @Override
    public GisQueryPort.RoadExtent resolveRoadExtent(String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            return GisQueryPort.RoadExtent.NONE;
        }
        GisQueryPort.RoadExtent byRoad = roadLayerExtent(kw);
        if (byRoad.present()) {
            return byRoad;
        }
        return addressExtent(kw);
    }

    private GisQueryPort.RoadExtent roadLayerExtent(String kw) {
        for (String table : ROAD_LAYERS) {
            List<Map<String, Object>> rows;
            try {
                rows = jdbc.queryForList(
                        "select NAME, GEOM_LL from " + table + " where NAME like ? limit " + ROAD_LAYER_ROW_LIMIT,
                        "%" + kw + "%");
            } catch (RuntimeException e) {

                continue;
            }
            double[] box = unionOfGeometry(rows);
            if (box != null) {
                String name = firstNonBlank(rows);
                return new GisQueryPort.RoadExtent(box[0], box[1], box[2], box[3], "road-layer", 0, 0, name);
            }
        }
        return GisQueryPort.RoadExtent.NONE;
    }

    private GisQueryPort.RoadExtent addressExtent(String kw) {
        Object[] args = {"%" + kw + "%", "%" + kw + "%"};
        String where = " where (ROAD like ? or ADDRESS like ?)";
        Extent line = extentOf("jsline", where, args);
        Extent point = extentOf("jspoint", where, args);
        if (line.count() == 0 && point.count() == 0) {
            return GisQueryPort.RoadExtent.NONE;
        }
        Extent merged = line.count() == 0 ? point : point.count() == 0 ? line : line.merge(point);
        return new GisQueryPort.RoadExtent(merged.minX(), merged.minY(), merged.maxX(), merged.maxY(),
                "address", line.count(), point.count(), kw);
    }

    private record Extent(double minX, double minY, double maxX, double maxY, int count) {

        Extent merge(Extent other) {
            return new Extent(Math.min(minX, other.minX), Math.min(minY, other.minY),
                    Math.max(maxX, other.maxX), Math.max(maxY, other.maxY), count + other.count);
        }
    }

    private Extent extentOf(String table, String where, Object[] args) {
        String sql = "select count(*), min(LL_XMIN), min(LL_YMIN), max(LL_XMAX), max(LL_YMAX) from "
                + table + where;
        return jdbc.query(sql, rs -> {
            if (!rs.next()) {
                return new Extent(0, 0, 0, 0, 0);
            }
            int count = rs.getInt(1);
            double[] box = new double[4];
            for (int i = 0; i < 4; i++) {
                box[i] = rs.getDouble(i + 2);
                if (rs.wasNull()) {
                    return new Extent(0, 0, 0, 0, 0);
                }
            }
            return new Extent(box[0], box[1], box[2], box[3], count);
        }, args);
    }

    private double[] unionOfGeometry(List<Map<String, Object>> rows) {
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        boolean any = false;
        for (Map<String, Object> row : rows) {
            Object geom = row.get("GEOM_LL");
            if (geom == null) {
                continue;
            }
            double[] box;
            try {
                box = boxOfCoordinates(JSON.readTree(geom.toString()).path("coordinates"));
            } catch (Exception e) {
                continue;
            }
            if (box == null) {
                continue;
            }
            minX = Math.min(minX, box[0]);
            minY = Math.min(minY, box[1]);
            maxX = Math.max(maxX, box[2]);
            maxY = Math.max(maxY, box[3]);
            any = true;
        }
        return any ? new double[] {minX, minY, maxX, maxY} : null;
    }

    private double[] boxOfCoordinates(com.fasterxml.jackson.databind.JsonNode coords) {
        if (coords == null || !coords.isArray() || coords.isEmpty()) {
            return null;
        }
        if (coords.get(0).isNumber()) {
            if (coords.size() < 2) {
                return null;
            }
            double x = coords.get(0).asDouble();
            double y = coords.get(1).asDouble();
            if (!Double.isFinite(x) || !Double.isFinite(y)) {
                return null;
            }
            return new double[] {x, y, x, y};
        }
        double[] union = null;
        for (com.fasterxml.jackson.databind.JsonNode child : coords) {
            double[] box = boxOfCoordinates(child);
            if (box == null) {
                continue;
            }
            union = union == null ? box : new double[] {
                Math.min(union[0], box[0]), Math.min(union[1], box[1]),
                Math.max(union[2], box[2]), Math.max(union[3], box[3])};
        }
        return union;
    }

    private String firstNonBlank(List<Map<String, Object>> rows) {
        for (Map<String, Object> row : rows) {
            Object name = row.get("NAME");
            if (name != null && !name.toString().isBlank()) {
                return name.toString().trim();
            }
        }
        return "";
    }

    private static final String VALVE_COLS = "OBJECTID,SCODE,EXP_NO,PNO,FEATURE,ADDRESS,MATERIAL,SPEC,DEEP,H,X,Y,"
            + "ROTANG,MAPNUMBER,MDATE,ROAD,ONOFF,STAURS,SETUP,DETAIL,KIND,WDEEP,KEYTYPE,ROADTYPE,MAKER,"
            + "SUR_DATE,DB_DATE,P_ID,REMARK,Demand,Head,M_P,M_D";

    @Override
    public ValvePage valves(String pno, String material, String spec, int pageNo, int pageSize) {

        int safePageNo = Math.max(pageNo, 1);
        int safePageSize = Math.min(Math.max(pageSize, 1), 200);

        StringBuilder where = new StringBuilder(" where SCODE = '阀门'");
        List<Object> args = new ArrayList<>();
        if (pno != null && !pno.isBlank()) {
            where.append(" and PNO like ?");
            args.add("%" + pno.trim() + "%");
        }
        if (material != null && !material.isBlank()) {
            where.append(" and MATERIAL like ?");
            args.add("%" + material.trim() + "%");
        }
        if (spec != null && !spec.isBlank()) {
            where.append(" and SPEC like ?");
            args.add("%" + spec.trim() + "%");
        }
        long total = jdbc.queryForObject("select count(*) from jspoint" + where, Long.class, args.toArray());
        long pages = total == 0 ? 0 : (total + safePageSize - 1) / safePageSize;
        long offset = (long) (safePageNo - 1) * safePageSize;
        List<Map<String, Object>> rows = jdbc.query(
                "select " + VALVE_COLS + " from jspoint" + where + " order by PNO limit ? offset ?",
                MAPPER, append(args, safePageSize, offset).toArray());
        return new ValvePage(rows, safePageNo, safePageSize, total, pages);
    }

    @Override
    public int updateValveOnOff(long objectId, String onoff) {
        return jdbc.update("update jspoint set ONOFF = ? where OBJECTID = ?", onoff, objectId);
    }

    private static List<Object> append(List<Object> list, Object... extra) {
        List<Object> out = new java.util.ArrayList<>(list);
        out.addAll(List.of(extra));
        return out;
    }

    private List<Map<String, Object>> run(String base, double[] bbox, String keyword, String column) {
        StringBuilder sql = new StringBuilder(base);
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" and ").append(column).append(" like ?");
            args.add("%" + keyword.trim() + "%");
        }
        if (bbox != null) {
            sql.append(BBOX);
            args.add(bbox[2]);
            args.add(bbox[0]);
            args.add(bbox[3]);
            args.add(bbox[1]);
        }
        sql.append(" order by OBJECTID");
        return jdbc.query(sql.toString(), MAPPER, args.toArray());
    }
}
