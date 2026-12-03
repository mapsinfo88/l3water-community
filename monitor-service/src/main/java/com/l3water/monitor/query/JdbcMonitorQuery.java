package com.l3water.monitor.query;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.l3water.monitor.config.MonitorDbUrlPresentCondition;

@Repository
@Conditional(MonitorDbUrlPresentCondition.class)
public class JdbcMonitorQuery implements MonitorQueryPort {

    private final JdbcTemplate jdbc;
    private final MonitorColumns cols;
    private final String scadaView;

    private final String realtimeView;
    private final String devicesTable;
    private final String bigUserView;
    private final String alarmSettingTable;
    private final List<String> areaRoots;

    private final String scadaMonthView;

    private final String bigUserAllView;

    private final String deviceParaTable;

    @Autowired(required = false)
    @Qualifier("yunyingDataSource")
    private DataSource yunyingDataSource;

    private static final List<String> YUNYING_KEYS = List.of(
            "daytotalflow", "dmaPJCXL", "dmaPJLSL", "yzOutWaterPress", "wltOutWaterPress",
            "minPress", "wltMinPress", "yzOutTurbidity", "wltOutTurbidity",
            "yzOutChlorine", "wltOutChlorine", "yzOutCSYD", "wltOutCSYD");

    public JdbcMonitorQuery(@Qualifier("monitorJdbcTemplate") JdbcTemplate jdbc,
                            MonitorColumns cols,
                            @Value("${l3.monitor.scada-view:v_scadaDay}") String scadaView,
                            @Value("${l3.monitor.realtime-view:v_scada}") String realtimeView,
                            @Value("${l3.monitor.devices.table:MonitorDevices}") String devicesTable,
                            @Value("${l3.monitor.biguser-view:v_bigUser}") String bigUserView,
                            @Value("${l3.monitor.alarm-setting-table:AlarmSetting}") String alarmSettingTable,
                            @Value("${l3.monitor.area.roots:dyh_c1,dyh_c2}") String areaRoots,
                            @Value("${l3.monitor.scada-month-view:v_scadaMonth}") String scadaMonthView,
                            @Value("${l3.monitor.biguser-all-view:v_bigUserAll}") String bigUserAllView,
                            @Value("${l3.monitor.device-para-table:MonitorDevicesparas}") String deviceParaTable) {
        this.jdbc = jdbc;
        this.cols = cols;
        this.scadaView = safe(scadaView);
        this.realtimeView = safe(realtimeView);
        this.devicesTable = safe(devicesTable);
        this.bigUserView = safe(bigUserView);
        this.alarmSettingTable = safe(alarmSettingTable);
        this.areaRoots = splitRoots(areaRoots);
        this.scadaMonthView = safe(scadaMonthView);
        this.bigUserAllView = safe(bigUserAllView);
        this.deviceParaTable = safe(deviceParaTable);
    }

    @Override
    public List<Map<String, Object>> selectDevicesByLevel(int levels) {

        return jdbc.queryForList("SELECT " + deviceColumns() + " FROM " + devicesTable
                + " WHERE levels <= ? ORDER BY orderindex", levels);
    }

    @Override
    public List<Map<String, Object>> selectSubDevidesByIds() {

        return jdbc.queryForList("SELECT " + deviceColumns() + " FROM " + devicesTable
                + " WHERE deviceType IN ('水源井','监测点') ORDER BY orderindex");
    }

    @Override
    public List<Map<String, Object>> selectDeviceByParentIdAndDeviceType(String deviceType, String parentCode) {

        return jdbc.queryForList("SELECT " + deviceColumns() + " FROM " + devicesTable
                + " WHERE deviceType = ? AND parentcode = ?", deviceType, parentCode);
    }

    private String deviceColumns() {
        return "id, deviceName, lon, lat, deviceType, code, parentcode, levels, "
                + "extendAttr, isleaf";
    }

    @Override
    public List<Map<String, Object>> selectAreas() {

        return jdbc.queryForList("SELECT AreaID AS code, AreaName AS deviceName, FAreaID AS parentcode, "
                + "AreaType, deviceType FROM AreaDevice");
    }

    @Override
    public List<Map<String, Object>> selectAreaByParentCodes() {

        if (areaRoots.isEmpty()) {
            return List.of();
        }
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < areaRoots.size(); i++) {
            placeholders.append(i == 0 ? "" : ",").append("?");
        }
        String sql = "WITH RECURSIVE f AS ("
                + " SELECT * FROM AreaDevice WHERE parentcode IN (" + placeholders + ")"
                + " UNION ALL "
                + " SELECT a.* FROM AreaDevice AS a INNER JOIN f AS b ON a.parentcode = b.AreaID"
                + ") SELECT AreaID AS code, AreaName AS deviceName, parentcode, AreaType, "
                + "'区域' AS deviceType FROM f";
        return jdbc.queryForList(sql, areaRoots.toArray());
    }

    @Override
    public List<Map<String, Object>> selectAreaDeviceRelateByAreaId(String areaId) {

        return jdbc.queryForList("SELECT MeterID AS code, Address AS deviceName, AreaID AS parentcode, "
                + "Longtitude AS lon, Latitude AS lat, Address AS address, '大用户' AS deviceType "
                + "FROM AreaDeviceRelate WHERE AreaID = ?", areaId);
    }

    @Override
    public Map<String, Object> selectWaterCellByCode(String code) {

        return first(jdbc.queryForList("SELECT " + waterCellColumns() + " FROM " + realtimeView
                + " WHERE code = ? GROUP BY code", code));
    }

    @Override
    public List<Map<String, Object>> selectWaterCellsAll() {

        return jdbc.queryForList("SELECT " + waterCellColumns() + " FROM " + realtimeView
                + " WHERE deviceType = '水源井'" + LEAF_PREDICATE + " GROUP BY code");
    }

    @Override
    public List<Map<String, Object>> selectWaterCellsByTypeAndParentCode(String deviceType, String parentCode) {

        return jdbc.queryForList("SELECT " + waterCellColumns() + " FROM " + realtimeView
                + " WHERE deviceType = ? AND parentcode = ? GROUP BY code", deviceType, parentCode);
    }

    @Override
    public List<Map<String, Object>> selectWorksByCode(String code) {

        return jdbc.queryForList("SELECT " + worksColumns()
                + ", MAX(Upper_Limit) AS upper_Limit, MAX(Lower_Limit) AS lower_Limit"
                + WATERWORKS_EXTEND_SELECT
                + " FROM " + realtimeView + " INNER JOIN " + alarmSettingTable + " ON Alarm_Code = code"
                + " WHERE code = ? GROUP BY code", code);
    }

    @Override
    public List<Map<String, Object>> selectWorksByDeviceType(String deviceType) {

        return jdbc.queryForList("SELECT " + worksColumns() + ", MAX(ValueDate) AS valueDate"
                + ", MAX(Upper_Limit) AS upper_Limit, MAX(Lower_Limit) AS lower_Limit"
                + WATERWORKS_EXTEND_SELECT
                + " FROM " + realtimeView + " INNER JOIN " + alarmSettingTable + " ON Alarm_Code = code"
                + " WHERE deviceType = ? GROUP BY code", deviceType);
    }

    @Override
    public List<Map<String, Object>> selectPressPointByTypeAndParentCode(String deviceType, String parentCode) {

        return jdbc.queryForList("SELECT " + pressPointColumns() + ", ValueDate AS valueDate"
                + ", MAX(Upper_Limit) AS upper_Limit, MAX(Lower_Limit) AS lower_Limit"
                + " FROM " + realtimeView + " INNER JOIN " + alarmSettingTable + " ON Alarm_Code = code"
                + " WHERE deviceType = ? AND parentcode = ? GROUP BY code, ValueDate",
                deviceType, parentCode);
    }

    @Override
    public List<Map<String, Object>> selectAllPressPoints() {
        return jdbc.queryForList("SELECT " + pressPointColumns() + ", MAX(ValueDate) AS valueDate"
                + ", MAX(Upper_Limit) AS upper_Limit, MAX(Lower_Limit) AS lower_Limit"
                + " FROM " + realtimeView
                + " LEFT JOIN " + alarmSettingTable + " ON Alarm_Code = code"
                + " WHERE deviceType = '监测点' GROUP BY code ORDER BY code");
    }

    @Override
    public List<Map<String, Object>> selectAllWaterQuality() {
        return jdbc.queryForList("SELECT code, MAX(deviceName) AS deviceName,"
                + " MAX(deviceType) AS deviceType, paraIndex, MAX(TagName) AS tagName,"
                + " MAX(Value) AS value, MAX(ValueDate) AS valueDate"
                + " FROM " + realtimeView
                + " WHERE (deviceType IN ('水厂', '水站') AND paraIndex IN (11, 13, 23, 24, 25))"
                + "    OR (deviceType = '加氯罐' AND paraIndex = 5)"
                + " GROUP BY code, paraIndex ORDER BY code, paraIndex");
    }

    @Override
    public Map<String, Object> selectPressPointByCode(String code) {

        return first(jdbc.queryForList("SELECT " + pressPointColumns()
                + ", MAX(ValueDate) AS valueDate"
                + ", MAX(Upper_Limit) AS upper_Limit, MAX(Lower_Limit) AS lower_Limit"
                + " FROM " + realtimeView + " INNER JOIN " + alarmSettingTable + " ON Alarm_Code = code"
                + " WHERE code = ? GROUP BY code", code));
    }

    @Override
    public List<Map<String, Object>> selectPumpByTypeAndParentCode(String deviceType, String parentCode) {

        return jdbc.queryForList("SELECT code, MAX(deviceName) AS deviceName, "
                + " MAX(deviceType) AS deviceType, "
                + " MAX(ValueDate) AS valueDate, "
                + " MAX(CASE paraIndex WHEN 1 THEN Value END) AS pumpRunStatus, "
                + " MAX(CASE paraIndex WHEN 2 THEN Value END) AS failureStatus, "
                + " MAX(CASE paraIndex WHEN 3 THEN Value END) AS electricPower "
                + " FROM " + realtimeView
                + " WHERE deviceType = ? AND parentcode = ? GROUP BY code, deviceName",
                deviceType, parentCode);
    }

    @Override
    public List<Map<String, Object>> selectAddChlorineByParentCode(String deviceType, String parentCode) {

        return jdbc.queryForList("SELECT code, MAX(deviceName) AS deviceName, "
                + " MAX(CASE paraIndex WHEN 1 THEN Value END) AS pumpRunStatus, "
                + " MAX(CASE paraIndex WHEN 2 THEN Value END) AS valveSwitchStatus, "
                + " MAX(CASE paraIndex WHEN 3 THEN Value END) AS chlorineTankLevel, "
                + " MAX(CASE paraIndex WHEN 4 THEN Value END) AS dosage, "
                + " CAST(MAX(CASE paraIndex WHEN 5 THEN Value END) AS DECIMAL(18,4)) AS outChlorine "
                + " FROM " + scadaView
                + " WHERE deviceType = ? AND parentcode = ? GROUP BY code, deviceName",
                deviceType, parentCode);
    }

    @Override
    public List<Map<String, Object>> selectPressureStationByTypeAndParentCode(String deviceType, String parentCode) {

        return jdbc.queryForList("SELECT code, deviceName, MAX(deviceType) AS deviceType, "
                + " MAX(CASE paraIndex WHEN 1 THEN Value END) AS pumpRunStatus, "
                + " MAX(CASE paraIndex WHEN 2 THEN Value END) AS failureStatus, "
                + " MAX(CASE paraIndex WHEN 3 THEN Value END) AS electricPower "
                + " FROM " + realtimeView
                + " WHERE deviceType = ? AND parentcode = ? GROUP BY code, deviceName",
                deviceType, parentCode);
    }

    @Override
    public List<Map<String, Object>> selectCompStationMonitorByCode(String code) {

        return jdbc.queryForList("SELECT " + compStationColumns() + COMP_STATION_EXTEND_SELECT
                + " FROM " + realtimeView + " WHERE code = ? GROUP BY code, deviceName", code);
    }

    @Override
    public List<Map<String, Object>> selectCompStationMonitorAll() {

        return jdbc.queryForList("SELECT " + compStationColumns() + COMP_STATION_EXTEND_SELECT
                + " FROM " + realtimeView + " WHERE deviceType = '加压站'" + LEAF_PREDICATE
                + " GROUP BY code, deviceName");
    }

    @Override
    public List<Map<String, Object>> selectYunYing() {
        if (yunyingDataSource == null) {
            return null;
        }
        List<Map<String, Object>> rows = new JdbcTemplate(yunyingDataSource)
                .queryForList("{call up_selectYunYing()}");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> normalized = new LinkedHashMap<>();
            for (String key : YUNYING_KEYS) {
                normalized.put(key, row.get(key));
            }
            out.add(normalized);
        }
        return out;
    }

    @Override
    public List<Map<String, Object>> selectBigUserMonitorByAreaId(String areaId) {

        return jdbc.queryForList("SELECT " + bigUserColumns() + " FROM " + bigUserView
                + " WHERE AreaID = ?", areaId);
    }

    @Override
    public List<Map<String, Object>> selectBigUserMonitorByAreaIds(List<String> areaIds) {

        if (areaIds == null || areaIds.isEmpty()) {
            return List.of();
        }
        StringBuilder ph = new StringBuilder();
        for (int i = 0; i < areaIds.size(); i++) {
            ph.append(i == 0 ? "" : ",").append("?");
        }
        return jdbc.queryForList("SELECT " + bigUserColumns() + " FROM " + bigUserView
                + " WHERE AreaID IN (" + ph + ")", areaIds.toArray());
    }

    @Override
    public List<Map<String, Object>> selectBigUserMonitorByBigUserId(String bigUserId) {

        return jdbc.queryForList("SELECT " + bigUserColumns() + ", ValueTime AS valueDate FROM "
                + bigUserView + " WHERE BigUserID = ?", bigUserId);
    }

    private String waterCellColumns() {
        return "code, MAX(parentcode) AS parentcode, MAX(lon) AS lon1, MAX(lat) AS lat2, "
                + "MAX(deviceName) AS deviceName, MAX(deviceType) AS deviceType, "
                + "MAX(ValueDate) AS valueDate, "
                + para(1, "pumpRunStatus", null)
                + " , " + para(2, "failureStatus", null)
                + " , " + para(3, "electricPower", null)
                + " , " + para(4, "outInstantFlow", "DECIMAL(18,2)")
                + " , " + para(5, "totalFlow", null)
                + " , " + para(6, "waterLevel", null)
                + " , " + para(7, "outPress", null)
                + " , " + para(8, "addPumpRunStatus1", null)
                + " , " + para(9, "addfailureStatus1", null)
                + " , " + para(11, "addPumpRunStatus2", null)
                + " , " + para(12, "addfailureStatus2", null);
    }

    private String worksColumns() {
        StringBuilder sb = new StringBuilder("code, MAX(parentcode) AS parentcode, MAX(lon) AS lon1, "
                + "MAX(lat) AS lat2, MAX(deviceType) AS deviceType, MAX(deviceName) AS deviceName");
        sb.append(" , ").append(para(1, "inTotalFlow", "DECIMAL(18,2)"));
        sb.append(" , ").append(para(2, "inInstantFlow", "DECIMAL(18,2)"));
        sb.append(" , ").append(para(3, "inTurbidity", "DECIMAL(18,4)"));
        sb.append(" , ").append(para(4, "poolLevel1", "DECIMAL(18,2)"));
        sb.append(" , ").append(para(5, "poolLevel2", "DECIMAL(18,2)"));
        sb.append(" , ").append(para(6, "poolLevel3", "DECIMAL(18,2)"));
        sb.append(" , ").append(para(7, "outTotalFlow", "DECIMAL(18,4)"));
        sb.append(" , ").append(para(8, "outInstantFlow", "DECIMAL(18,2)"));
        sb.append(" , ").append(para(9, "outInstantFlow2", "DECIMAL(18,2)"));
        sb.append(" , ").append(para(10, "outWaterPress", "DECIMAL(18,4)"));
        sb.append(" , ").append(para(11, "outTurbidity", "DECIMAL(18,4)"));
        sb.append(" , ").append(para(12, "outChlorine", "DECIMAL(18,4)"));
        sb.append(" , ").append(para(13, "outCSYD", "DECIMAL(18,4)"));
        return sb.toString();
    }

    private String pressPointColumns() {
        return "code, MAX(parentcode) AS parentcode, MAX(lon) AS lon1, MAX(lat) AS lat2, "
                + "MAX(deviceName) AS deviceName, MAX(deviceType) AS deviceType, "
                + para(1, "press", "DECIMAL(18,4)");
    }

    private String compStationColumns() {
        return "code, MAX(parentcode) AS parentcode, deviceName, MAX(lon) AS lon1, MAX(lat) AS lat2, "
                + "MAX(deviceType) AS deviceType, "
                + para(1, "inWaterPress", null)
                + " , " + para(2, "outWaterPress", null)
                + " , " + para(3, "outInstantFlow", null)
                + " , " + para(4, "totalFlow", null);
    }

    private String bigUserColumns() {
        return "BigUserID AS code, AreaID AS parentcode, BigUserID AS deviceName, "
                + "Longtitude AS lon1, Latitude AS lat2, Flow AS flow, totalFlow AS totalFlow, "
                + "press AS press, Address AS address, '大用户' AS deviceType";
    }

    private static String para(int index, String alias, String castType) {
        String expr = "MAX(CASE paraIndex WHEN " + index + " THEN Value END)";
        if (castType != null) {
            expr = "CAST(" + expr + " AS " + castType + ")";
        }
        return expr + " AS " + alias;
    }

    @Override
    public List<Map<String, Object>> selectMonitorParaByDeviceCodeAndParaIndex(String deviceCode,
                                                                              Integer paraIndex) {

        return jdbc.queryForList("SELECT id, deviceCode, paraName, paraIndex, paraNameCN FROM "
                + deviceParaTable + " WHERE deviceCode = ? AND paraIndex = ?", deviceCode, paraIndex);
    }

    @Override
    public String resolveTagNameByIndex(String code, int paraIndex) {

        return firstTagName("SELECT paraName FROM " + deviceParaTable
                + " WHERE deviceCode = ? AND paraIndex = ? LIMIT 1", code, paraIndex);
    }

    @Override
    public String resolveTagNameByCnName(String code, String paraNameCn) {

        return firstTagName("SELECT paraName FROM " + deviceParaTable
                + " WHERE deviceCode = ? AND paraNameCN = ? LIMIT 1", code, paraNameCn);
    }

    private String firstTagName(String sql, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
        if (rows.isEmpty()) {
            return null;
        }
        Object v = rows.get(0).get("paraName");
        return v == null ? null : v.toString();
    }

    @Override
    public List<List<Object>> selectCurveByTagName(String code, String tagName,
                                                   java.sql.Timestamp start, java.sql.Timestamp end) {

        List<List<Object>> out = new ArrayList<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT ValueDate, Value FROM " + scadaView
                        + " WHERE code = ? AND TagName = ? AND ValueDate BETWEEN ? AND ?"
                        + " ORDER BY ValueDate", code, tagName, start, end)) {
            out.add(Arrays.asList(epochMillis(row.get("ValueDate")), row.get("Value")));
        }
        return out;
    }

    @Override
    public List<List<Object>> selectBigUserCurve(String bigUserId, String field,
                                                 java.sql.Timestamp start, java.sql.Timestamp end) {

        String column = bigUserCurveColumn(field);
        List<List<Object>> out = new ArrayList<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT ValueTime, " + column + " FROM " + bigUserAllView
                        + " WHERE BigUserID = ? AND ValueTime BETWEEN ? AND ?"
                        + " ORDER BY ValueTime", bigUserId, start, end)) {
            out.add(Arrays.asList(epochMillis(row.get("ValueTime")), row.get(column)));
        }
        return out;
    }

    private static String bigUserCurveColumn(String field) {
        return switch (field == null ? "" : field) {
            case "flow" -> "Flow";
            case "totalFlow" -> "totalFlow";
            case "press" -> "press";
            case "address" -> "Address";
            default -> throw new IllegalArgumentException(
                    "unknown bigUser curve field: " + field + " (expect flow|totalFlow|press|address)");
        };
    }

    @Override
    public PageData selectWellHistoryPage(String code, java.sql.Timestamp start, java.sql.Timestamp end,
                                          long pageNo, long pageSize) {

        return paged(pageNo, pageSize,

                "SELECT " + waterCellColumns()
                        + " FROM " + scadaMonthView
                        + " WHERE code = ? AND ValueDate BETWEEN ? AND ?"
                        + " GROUP BY code, ValueDate1 ORDER BY ValueDate1",
                code, start, end);
    }

    @Override
    public PageData selectWorksHistoryPage(String code, java.sql.Timestamp start, java.sql.Timestamp end,
                                           long pageNo, long pageSize) {

        return paged(pageNo, pageSize,
                "SELECT " + worksColumns() + ", MAX(ValueDate) AS valueDate"
                        + " FROM " + scadaMonthView
                        + " WHERE code = ? AND ValueDate BETWEEN ? AND ?"
                        + " GROUP BY code, ValueDate1 ORDER BY ValueDate1",
                code, start, end);
    }

    @Override
    public PageData selectPressPointHistoryPage(String code, java.sql.Timestamp start, java.sql.Timestamp end,
                                                long pageNo, long pageSize) {

        return paged(pageNo, pageSize,
                "SELECT " + pressPointColumns() + ", MAX(ValueDate) AS valueDate"
                        + " FROM " + scadaMonthView
                        + " WHERE code = ? AND ValueDate BETWEEN ? AND ?"
                        + " GROUP BY code, ValueDate1 ORDER BY ValueDate1",
                code, start, end);
    }

    @Override
    public PageData selectBigUserHistoryPage(String bigUserId, java.sql.Timestamp start, java.sql.Timestamp end,
                                             long pageNo, long pageSize) {

        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + bigUserAllView
                        + " WHERE BigUserID = ? AND ValueTime BETWEEN ? AND ?", Long.class,
                bigUserId, start, end);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT " + bigUserColumns() + ", ValueTime AS valueDate FROM " + bigUserAllView
                        + " WHERE BigUserID = ? AND ValueTime BETWEEN ? AND ?"
                        + " ORDER BY ValueTime LIMIT ? OFFSET ?",
                bigUserId, start, end, pageSize, (pageNo - 1) * pageSize);
        return new PageData(pageNo, pageSize, total == null ? 0 : total, rows);
    }

    private PageData paged(long pageNo, long pageSize, String baseSql, Object... args) {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + baseSql + ") t", Long.class, args);
        List<Map<String, Object>> rows = jdbc.queryForList(
                baseSql + " LIMIT ? OFFSET ?", append(args, pageSize, (pageNo - 1) * pageSize));
        return new PageData(pageNo, pageSize, total == null ? 0 : total, rows);
    }

    private static Object[] append(Object[] a, Object... more) {
        Object[] out = new Object[a.length + more.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(more, 0, out, a.length, more.length);
        return out;
    }

    private static Long epochMillis(Object v) {
        if (v instanceof java.sql.Timestamp ts) {
            return ts.getTime();
        }
        if (v instanceof java.time.LocalDateTime dt) {
            return dt.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        return null;
    }

    private static final String LEAF_PREDICATE = " AND isleaf = '1'";

    private static final String WATERWORKS_EXTEND_SELECT = ", MAX(extendAttr) AS waterworkName";

    private static final String COMP_STATION_EXTEND_SELECT = " , MAX(extendAttr) AS deviceName2";

    public Map<String, Object> dialectReport() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("scadaView", scadaView);
        m.put("scadaViewExists", cols.exists(scadaView));
        m.put("realtimeView", realtimeView);
        m.put("realtimeViewExists", cols.exists(realtimeView));
        m.put("realtime_has_isleaf", cols.has(realtimeView, "isleaf"));
        m.put("realtime_has_extendAttr", cols.has(realtimeView, "extendAttr"));
        m.put("scada_has_isleaf", cols.has(scadaView, "isleaf"));
        m.put("scada_has_extendAttr", cols.has(scadaView, "extendAttr"));
        m.put("scadaMonthView", scadaMonthView);
        m.put("scadaMonth_has_ValueDate1", cols.has(scadaMonthView, "ValueDate1"));
        m.put("devicesTable", devicesTable);
        m.put("devices_has_orderindex", cols.has(devicesTable, "orderindex"));
        m.put("devices_has_extendAttr", cols.has(devicesTable, "extendAttr"));
        m.put("bigUserView", bigUserView);
        m.put("bigUserViewExists", cols.exists(bigUserView));
        m.put("bigUserAllView", bigUserAllView);
        m.put("bigUserAllViewExists", cols.exists(bigUserAllView));
        m.put("alarmSettingTable", alarmSettingTable);
        m.put("areaRoots", areaRoots);

        m.put("deviceParaTable", deviceParaTable);
        m.put("deviceParaExists", cols.exists(deviceParaTable));
        m.put("deviceParaRows", countQuiet("SELECT count(*) FROM " + deviceParaTable));
        m.put("deviceParaDevices",
                countQuiet("SELECT count(distinct deviceCode) FROM " + deviceParaTable));
        m.put("deviceParaNullCnName",
                countQuiet("SELECT count(*) FROM " + deviceParaTable + " WHERE paraNameCN IS NULL"));
        m.put("deviceParaAmbiguousKeys", countQuiet("SELECT count(*) FROM (SELECT deviceCode, paraIndex"
                + " FROM " + deviceParaTable + " GROUP BY deviceCode, paraIndex HAVING count(*) > 1) t"));
        return m;
    }

    private Long countQuiet(String sql) {
        try {
            return jdbc.queryForObject(sql, Long.class);
        } catch (DataAccessException e) {
            return null;
        }
    }

    private static <T> Map<String, Object> first(List<Map<String, Object>> rows) {
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static List<String> splitRoots(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null) {
            return out;
        }
        for (String s : csv.split(",")) {
            String t = s.trim();
            if (!t.isEmpty()) {
                out.add(t);
            }
        }
        return out;
    }

    private static String safe(String name) {
        if (name == null || !name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            throw new IllegalStateException(
                    "invalid object name in config: '" + name + "' (expect [A-Za-z_][A-Za-z0-9_]*)");
        }
        return name;
    }
}
