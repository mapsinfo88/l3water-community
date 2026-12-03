package com.l3water.monitor.query;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import com.l3water.monitor.config.MonitorQueryNoDbCondition;

@Repository
@Profile("test")
@Conditional(MonitorQueryNoDbCondition.class)
public class InMemoryMonitorQuery implements MonitorQueryPort {

    @Override
    public List<Map<String, Object>> selectDevicesByLevel(int levels) {
        return List.of(device("SC001", "样例水源井", "水源井", "RT01", 1));
    }

    @Override
    public List<Map<String, Object>> selectSubDevidesByIds() {
        return List.of(
                device("SC001", "样例水源井", "水源井", "RT01", 3),
                device("PP001", "样例监测点", "监测点", "RT01", 3));
    }

    @Override
    public List<Map<String, Object>> selectDeviceByParentIdAndDeviceType(String deviceType, String parentCode) {
        if (blank(deviceType) || blank(parentCode)) {
            return List.of();
        }
        return List.of(device(parentCode + "-01", "样例" + deviceType, deviceType, parentCode, 3));
    }

    @Override
    public List<Map<String, Object>> selectAreas() {
        return List.of(Map.of(
                "code", "AREA-ROOT", "deviceName", "样例区域", "parentcode", "",
                "AreaType", 1, "deviceType", "区域"));
    }

    @Override
    public List<Map<String, Object>> selectAreaByParentCodes() {
        return List.of(Map.of(
                "code", "AREA-SUB", "deviceName", "样例子区域", "parentcode", "AREA-ROOT",
                "AreaType", 2, "deviceType", "区域"));
    }

    @Override
    public List<Map<String, Object>> selectAreaDeviceRelateByAreaId(String areaId) {
        if (blank(areaId)) {
            return List.of();
        }
        return List.of(Map.of(
                "code", areaId + "-M001", "deviceName", "样例水表", "parentcode", areaId,
                "lon", "117.0", "lat", "36.6", "address", "样例地址", "deviceType", "大用户"));
    }

    @Override
    public Map<String, Object> selectWaterCellByCode(String code) {
        if (blank(code)) {
            return null;
        }
        return waterCell(code, "RT01");
    }

    @Override
    public List<Map<String, Object>> selectWaterCellsAll() {
        return List.of(waterCell("SC001", "RT01"), waterCell("SC002", "RT01"));
    }

    @Override
    public List<Map<String, Object>> selectWaterCellsByTypeAndParentCode(String deviceType, String parentCode) {
        if (blank(deviceType) || blank(parentCode)) {
            return List.of();
        }
        return List.of(waterCell(parentCode + "-01", parentCode));
    }

    @Override
    public List<Map<String, Object>> selectWorksByCode(String code) {
        if (blank(code)) {
            return List.of();
        }
        return List.of(works(code, "RT01"));
    }

    @Override
    public List<Map<String, Object>> selectWorksByDeviceType(String deviceType) {
        if (blank(deviceType)) {
            return List.of();
        }
        return List.of(works("WC001", "RT01"));
    }

    @Override
    public List<Map<String, Object>> selectPressPointByTypeAndParentCode(String deviceType, String parentCode) {
        if (blank(deviceType) || blank(parentCode)) {
            return List.of();
        }
        return List.of(pressPoint(parentCode + "-PP01", parentCode));
    }

    @Override
    public List<Map<String, Object>> selectAllPressPoints() {
        return List.of(pressPoint("PP001", "RT01"), pressPoint("PP002", "RT02"));
    }

    @Override
    public List<Map<String, Object>> selectAllWaterQuality() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", "WS001");
        row.put("deviceName", "水站");
        row.put("deviceType", "水站");
        row.put("paraIndex", 23);
        row.put("tagName", "CSZD");
        row.put("value", 0.16);
        row.put("valueDate", System.currentTimeMillis());
        return List.of(row);
    }

    @Override
    public Map<String, Object> selectPressPointByCode(String code) {
        if (blank(code)) {
            return null;
        }
        return pressPoint(code, "RT01");
    }

    @Override
    public List<Map<String, Object>> selectPumpByTypeAndParentCode(String deviceType, String parentCode) {
        if (blank(deviceType) || blank(parentCode)) {
            return List.of();
        }
        return List.of(pump(parentCode + "-PM01", parentCode));
    }

    @Override
    public List<Map<String, Object>> selectAddChlorineByParentCode(String deviceType, String parentCode) {
        if (blank(deviceType) || blank(parentCode)) {
            return List.of();
        }
        return List.of(addChlorine(parentCode + "-CL01", parentCode));
    }

    @Override
    public List<Map<String, Object>> selectPressureStationByTypeAndParentCode(String deviceType, String parentCode) {
        if (blank(deviceType) || blank(parentCode)) {
            return List.of();
        }
        return List.of(pressureStation(parentCode + "-PS01", deviceType, parentCode));
    }

    @Override
    public List<Map<String, Object>> selectCompStationMonitorByCode(String code) {
        if (blank(code)) {
            return List.of();
        }
        return List.of(compStation(code, "RT01"));
    }

    @Override
    public List<Map<String, Object>> selectCompStationMonitorAll() {
        return List.of(compStation("CS001", "RT01"));
    }

    @Override
    public List<Map<String, Object>> selectYunYing() {

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("daytotalflow", 44875.0);
        m.put("dmaPJCXL", null);
        m.put("dmaPJLSL", null);
        m.put("yzOutWaterPress", 0.35);
        m.put("wltOutWaterPress", null);
        m.put("minPress", -0.2);
        m.put("wltMinPress", null);
        m.put("yzOutTurbidity", 0.16);
        m.put("wltOutTurbidity", null);
        m.put("yzOutChlorine", null);
        m.put("wltOutChlorine", null);
        m.put("yzOutCSYD", 412.69);
        m.put("wltOutCSYD", null);
        return List.of(m);
    }

    @Override
    public List<Map<String, Object>> selectBigUserMonitorByAreaId(String areaId) {
        if (blank(areaId)) {
            return List.of();
        }
        return List.of(bigUser(areaId + "-M001", areaId, false));
    }

    @Override
    public List<Map<String, Object>> selectBigUserMonitorByAreaIds(List<String> areaIds) {
        if (areaIds == null || areaIds.isEmpty()) {
            return List.of();
        }
        return List.of(bigUser(areaIds.get(0) + "-M001", areaIds.get(0), false));
    }

    @Override
    public List<Map<String, Object>> selectBigUserMonitorByBigUserId(String bigUserId) {
        if (blank(bigUserId)) {
            return List.of();
        }
        return List.of(bigUser(bigUserId, "AREA-ROOT", true));
    }

    private static Map<String, Object> device(String code, String name, String type, String parent, int levels) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", 1);
        m.put("deviceName", name);
        m.put("lon", "117.0");
        m.put("lat", "36.6");
        m.put("deviceType", type);
        m.put("code", code);
        m.put("parentcode", parent);
        m.put("levels", levels);
        m.put("extendAttr", "");
        m.put("isleaf", "1");
        return m;
    }

    private static Map<String, Object> waterCell(String code, String parent) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("parentcode", parent);
        m.put("lon1", "117.0");
        m.put("lat2", "36.6");
        m.put("deviceName", "样例水源井");
        m.put("deviceType", "水源井");
        m.put("pumpRunStatus", 1);
        m.put("failureStatus", 0);
        m.put("electricPower", 128.5);
        m.put("outInstantFlow", 356.2);
        m.put("totalFlow", 812345.6);
        m.put("waterLevel", 12.4);
        m.put("outPress", 0.42);
        m.put("addPumpRunStatus1", 1);
        m.put("addfailureStatus1", 0);
        m.put("addPumpRunStatus2", 0);
        m.put("addfailureStatus2", 0);
        return m;
    }

    private static Map<String, Object> works(String code, String parent) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("parentcode", parent);
        m.put("lon1", "117.0");
        m.put("lat2", "36.6");
        m.put("deviceType", "水厂");
        m.put("deviceName", "样例水厂");
        m.put("inTotalFlow", 90210.5);
        m.put("inInstantFlow", 420.5);
        m.put("inTurbidity", 1.2);
        m.put("poolLevel1", 3.2);
        m.put("poolLevel2", 3.1);
        m.put("poolLevel3", 2.9);
        m.put("outTotalFlow", 88400.2);
        m.put("outInstantFlow", 398.2);
        m.put("outInstantFlow2", 210.4);
        m.put("outWaterPress", 0.38);
        m.put("outTurbidity", 0.3);
        m.put("outChlorine", 0.42);
        m.put("outCSYD", 1.1);
        m.put("upper_Limit", 5);
        m.put("lower_Limit", 1);
        return m;
    }

    private static Map<String, Object> pressPoint(String code, String parent) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("parentcode", parent);
        m.put("lon1", "117.0");
        m.put("lat2", "36.6");
        m.put("deviceName", "样例压力点");
        m.put("deviceType", "监测点");
        m.put("valueDate", 1730083200000L);
        m.put("press", 0.36);
        m.put("upper_Limit", 5);
        m.put("lower_Limit", 1);
        return m;
    }

    private static Map<String, Object> pump(String code, String parent) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("deviceName", "样例配水泵");
        m.put("pumpRunStatus", 1);
        m.put("failureStatus", 0);
        m.put("electricPower", 62.1);
        return m;
    }

    private static Map<String, Object> addChlorine(String code, String parent) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("deviceName", "样例加氯罐");
        m.put("pumpRunStatus", 1);
        m.put("valveSwitchStatus", 1);
        m.put("chlorineTankLevel", 68.5);
        m.put("dosage", 12.4);
        m.put("outChlorine", 0.42);
        return m;
    }

    private static Map<String, Object> pressureStation(String code, String type, String parent) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("deviceName", "样例加压泵");
        m.put("deviceType", type);
        m.put("pumpRunStatus", 1);
        m.put("failureStatus", 0);
        m.put("electricPower", 48.7);
        return m;
    }

    private static Map<String, Object> compStation(String code, String parent) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("parentcode", parent);
        m.put("deviceName", "样例加压站");
        m.put("lon1", "117.0");
        m.put("lat2", "36.6");
        m.put("deviceType", "加压站");
        m.put("inWaterPress", 0.22);
        m.put("outWaterPress", 0.45);
        m.put("outInstantFlow", 210.4);
        m.put("totalFlow", 45012.3);
        return m;
    }

    private static Map<String, Object> bigUser(String code, String areaId, boolean withTime) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("parentcode", areaId);
        m.put("deviceName", code);
        m.put("lon1", "117.0");
        m.put("lat2", "36.6");
        m.put("flow", 12.4);
        m.put("totalFlow", 45012.3);
        m.put("press", 0.31);
        m.put("address", "样例地址");
        m.put("deviceType", "大用户");
        if (withTime) {
            m.put("valueDate", "2026-01-01 00:00:00.000");
        }
        return m;
    }

    @Override
    public List<Map<String, Object>> selectMonitorParaByDeviceCodeAndParaIndex(String deviceCode,
                                                                             Integer paraIndex) {
        return List.of();
    }

    @Override
    public String resolveTagNameByIndex(String code, int paraIndex) {
        return null;
    }

    @Override
    public String resolveTagNameByCnName(String code, String paraNameCn) {
        return null;
    }

    @Override
    public List<List<Object>> selectCurveByTagName(String code, String tagName,
                                                   java.sql.Timestamp start, java.sql.Timestamp end) {
        return List.of();
    }

    @Override
    public List<List<Object>> selectBigUserCurve(String bigUserId, String field,
                                                 java.sql.Timestamp start, java.sql.Timestamp end) {
        return List.of();
    }

    @Override
    public PageData selectWellHistoryPage(String code, java.sql.Timestamp start, java.sql.Timestamp end,
                                          long pageNo, long pageSize) {
        return PageData.empty(pageNo, pageSize);
    }

    @Override
    public PageData selectWorksHistoryPage(String code, java.sql.Timestamp start, java.sql.Timestamp end,
                                           long pageNo, long pageSize) {
        return PageData.empty(pageNo, pageSize);
    }

    @Override
    public PageData selectPressPointHistoryPage(String code, java.sql.Timestamp start, java.sql.Timestamp end,
                                                long pageNo, long pageSize) {
        return PageData.empty(pageNo, pageSize);
    }

    @Override
    public PageData selectBigUserHistoryPage(String bigUserId, java.sql.Timestamp start, java.sql.Timestamp end,
                                             long pageNo, long pageSize) {
        return PageData.empty(pageNo, pageSize);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
