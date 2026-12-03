package com.l3water.monitor.query;

import java.util.List;
import java.util.Map;

public interface MonitorQueryPort {

    List<Map<String, Object>> selectDevicesByLevel(int levels);

    List<Map<String, Object>> selectSubDevidesByIds();

    List<Map<String, Object>> selectDeviceByParentIdAndDeviceType(String deviceType, String parentCode);

    List<Map<String, Object>> selectAreas();

    List<Map<String, Object>> selectAreaByParentCodes();

    List<Map<String, Object>> selectAreaDeviceRelateByAreaId(String areaId);

    Map<String, Object> selectWaterCellByCode(String code);

    List<Map<String, Object>> selectWaterCellsAll();

    List<Map<String, Object>> selectWaterCellsByTypeAndParentCode(String deviceType, String parentCode);

    List<Map<String, Object>> selectWorksByCode(String code);

    List<Map<String, Object>> selectWorksByDeviceType(String deviceType);

    List<Map<String, Object>> selectPressPointByTypeAndParentCode(String deviceType, String parentCode);

    List<Map<String, Object>> selectAllPressPoints();

    List<Map<String, Object>> selectAllWaterQuality();

    Map<String, Object> selectPressPointByCode(String code);

    List<Map<String, Object>> selectPumpByTypeAndParentCode(String deviceType, String parentCode);

    List<Map<String, Object>> selectAddChlorineByParentCode(String deviceType, String parentCode);

    List<Map<String, Object>> selectPressureStationByTypeAndParentCode(String deviceType, String parentCode);

    List<Map<String, Object>> selectCompStationMonitorByCode(String code);

    List<Map<String, Object>> selectCompStationMonitorAll();

    List<Map<String, Object>> selectYunYing();

    List<Map<String, Object>> selectBigUserMonitorByAreaId(String areaId);

    List<Map<String, Object>> selectBigUserMonitorByAreaIds(List<String> areaIds);

    List<Map<String, Object>> selectBigUserMonitorByBigUserId(String bigUserId);

    List<Map<String, Object>> selectMonitorParaByDeviceCodeAndParaIndex(String deviceCode, Integer paraIndex);

    String resolveTagNameByIndex(String code, int paraIndex);

    String resolveTagNameByCnName(String code, String paraNameCn);

    List<List<Object>> selectCurveByTagName(String code, String tagName,
                                            java.sql.Timestamp start, java.sql.Timestamp end);

    List<List<Object>> selectBigUserCurve(String bigUserId, String field,
                                          java.sql.Timestamp start, java.sql.Timestamp end);

    PageData selectWellHistoryPage(String code, java.sql.Timestamp start, java.sql.Timestamp end,
                                   long pageNo, long pageSize);

    PageData selectWorksHistoryPage(String code, java.sql.Timestamp start, java.sql.Timestamp end,
                                    long pageNo, long pageSize);

    PageData selectPressPointHistoryPage(String code, java.sql.Timestamp start, java.sql.Timestamp end,
                                         long pageNo, long pageSize);

    PageData selectBigUserHistoryPage(String bigUserId, java.sql.Timestamp start, java.sql.Timestamp end,
                                      long pageNo, long pageSize);
}
