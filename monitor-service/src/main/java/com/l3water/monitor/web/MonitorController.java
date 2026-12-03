package com.l3water.monitor.web;

import com.l3water.monitor.query.JdbcMonitorQuery;
import com.l3water.monitor.query.MonitorQueryPort;
import com.l3water.monitor.service.MonitorAggregateService;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MonitorController {

    private static final List<Map<String, Object>> ROUTES = List.of(
            route("/vdms/device/selectDevicesByLevel.do", "device.selectDevicesByLevel", "levels(必填,int)"),
            route("/vdms/device/selectSubDevidesByIds.do", "device.selectSubDevidesByIds", "无"),
            route("/vdms/device/selectDevideByParentIdAndDeviceType.do", "device.selectDevideByParentIdAndDeviceType",
                    "deviceType,parentcode"),
            route("/vdms/area/selectAreas.do", "area.selectAreas", "无"),
            route("/vdms/area/selectAreaByParentCodes.do", "area.selectAreaByParentCodes",
                    "无（根列表在服务端配置）"),
            route("/vdms/areaRelate/selectAreaDeviceRelateByAreaId.do", "areaRelate.selectAreaDeviceRelateByAreaId",
                    "areaId"),
            route("/vdms/monnitor/selectWaterCellByCode.do", "monnitor.selectWaterCellByCode", "code"),
            route("/vdms/monnitor/selectAll.do", "monnitor.selectAll", "无"),
            route("/vdms/monnitor/selectMonitorAll.do", "monnitor.selectMonitorAll", "paras,paras2"),
            route("/vdms/monnitor/selectByDeviceTypeAndPrentCode.do", "monnitor.selectByDeviceTypeAndPrentCode",
                    "deviceType,parentCode"),
            route("/vdms/monnitor/selectWorksByCode.do", "monnitor.selectWorksByCode", "code"),
            route("/vdms/monnitor/selectPressPointByDeviceTypeAndPrentCode.do",
                    "monnitor.selectPressPointByDeviceTypeAndPrentCode", "deviceType,parentCode"),
            route("/vdms/monnitor/selectPressPointByCode.do", "monnitor.selectPressPointByCode", "code"),
            route("/vdms/monnitor/selectAllPressPoints.do", "monnitor.selectAllPressPoints", "无"),
            route("/vdms/monnitor/selectAllWaterQuality.do", "monnitor.selectAllWaterQuality", "无"),
            route("/vdms/monnitor/selectPupmByDeviceTypeAndPrentCode.do",
                    "monnitor.selectPupmByDeviceTypeAndPrentCode", "deviceType,parentCode"),
            route("/vdms/monnitor/selectAddChlorineByDeviceTypeAndPrentCode.do",
                    "monnitor.selectAddChlorineByDeviceTypeAndPrentCode", "deviceType,parentCode"),
            route("/vdms/monnitor/selectPressureStationByDeviceTypeAndPrentCode.do",
                    "monnitor.selectPressureStationByDeviceTypeAndPrentCode", "deviceType,parentCode"),
            route("/vdms/monnitor/selectCompStationMonitorByCode.do", "monnitor.selectCompStationMonitorByCode",
                    "code"),
            route("/vdms/monnitor/procedureUp_selectYunYing.do", "monnitor.selectYunYing", "无"),
            route("/vdms/bigUser/selectBigUserMonitorByAreaID.do", "bigUser.selectBigUserMonitorByAreaID",
                    "areaId"),
            route("/vdms/bigUser/selectBigUserMonitorByBigUserID.do", "bigUser.selectBigUserMonitorByBigUserID",
                    "bigUserID"),

            route("/vdms/devicepara/selectMonitorParaByDeviceCodeAndParaIndex.do",
                    "devicepara.selectMonitorParaByDeviceCodeAndParaIndex", "deviceCode,paraIndex(都可为缺省)"),

            route("/vdms/monnitor/selectWellSinglByCodeAndTime.do", "monnitor.selectWellSinglByCodeAndTime",
                    "code,startTime,endTime,fieldName(paraNameCN 列值,权威)"),
            route("/vdms/monnitor/selectWellTwoByCodeAndTime.do", "monnitor.selectWellTwoByCodeAndTime",
                    "code,startTime,endTime,twoFieldName(paraNameCN 列值,逗号分隔)"),
            route("/vdms/monnitor/selectWorksByCodeAndTime.do", "monnitor.selectWorksByCodeAndTime",
                    "code,startTime,endTime,twoFieldName(paraNameCN 列值,逗号分隔)"),
            route("/vdms/monnitor/selectWorkSinglByCodeAndTime.do", "monnitor.selectWorkSinglByCodeAndTime",
                    "code,startTime,endTime,fieldName(忽略),paraIndex(权威)"),
            route("/vdms/monnitor/selectPumpSinglByCodeAndTime.do", "monnitor.selectPumpSinglByCodeAndTime",
                    "code,startTime,endTime,fieldName(忽略),paraIndex(权威)"),
            route("/vdms/monnitor/selectAddChlorineSinglByCodeAndTime.do",
                    "monnitor.selectAddChlorineSinglByCodeAndTime",
                    "code,startTime,endTime,fieldName(忽略),paraIndex(权威)"),
            route("/vdms/monnitor/selectPressureStationSinglByCodeAndTime.do",
                    "monnitor.selectPressureStationSinglByCodeAndTime",
                    "code,startTime,endTime,fieldName(忽略),paraIndex(权威)"),
            route("/vdms/monnitor/selectCompStationSinglByCodeAndTime.do",
                    "monnitor.selectCompStationSinglByCodeAndTime",
                    "code,startTime,endTime,fieldName(忽略),paraIndex(权威)"),
            route("/vdms/monnitor/selectPressPointByCodeAndTime.do", "monnitor.selectPressPointByCodeAndTime",
                    "code,startTime,endTime（无 fieldName，键名 press）"),
            route("/vdms/bigUser/selectBigUserMonitorSinglByCodeAndTime.do",
                    "bigUser.selectBigUserMonitorSinglByCodeAndTime",
                    "bigUserID,startTime,endTime,field(flow|totalFlow|press|address)"),
            route("/vdms/monnitor/selectWellByCodeAndTimePage.do", "monnitor.selectWellByCodeAndTimePage",
                    "code,startTime,endTime,pageNo,PageSize(大写P)"),
            route("/vdms/monnitor/selectWorksByCodeAndTimePage.do", "monnitor.selectWorksByCodeAndTimePage",
                    "code,startTime,endTime,pageNo,PageSize(大写P)"),
            route("/vdms/monnitor/selectPressPointByCodeAndTimePage.do",
                    "monnitor.selectPressPointByCodeAndTimePage",
                    "code,startTime,endTime,pageNo,PageSize(大写P)"),
            route("/vdms/bigUser/selectBigUserMonitorByCodeAndTimePage.do",
                    "bigUser.selectBigUserMonitorByCodeAndTimePage",
                    "bigUserID,startTime,endTime,pageNo,PageSize(大写P)"));

    private final MonitorQueryPort query;
    private final MonitorAggregateService aggregate;
    private final boolean dbBacked;

    @Autowired(required = false)
    private JdbcMonitorQuery jdbcQuery;

    public MonitorController(MonitorQueryPort query,
                             MonitorAggregateService aggregate,
                             @Value("${monitor.datasource.url:}") String dbUrl) {
        this.query = query;
        this.aggregate = aggregate;
        this.dbBacked = dbUrl != null && !dbUrl.isBlank();
    }

    @GetMapping("/device/selectDevicesByLevel.do")
    public Map<String, Object> selectDevicesByLevel(@RequestParam("levels") int levels) {
        return CodeEnvelope.success(query.selectDevicesByLevel(levels)).toMap();
    }

    @GetMapping("/device/selectSubDevidesByIds.do")
    public Map<String, Object> selectSubDevidesByIds() {
        return CodeEnvelope.success(query.selectSubDevidesByIds()).toMap();
    }

    @GetMapping("/device/selectDevideByParentIdAndDeviceType.do")
    public Map<String, Object> selectDeviceByParentIdAndDeviceType(
            @RequestParam("deviceType") String deviceType,
            @RequestParam("parentcode") String parentCode) {
        return CodeEnvelope.success(
                query.selectDeviceByParentIdAndDeviceType(deviceType, parentCode)).toMap();
    }

    @GetMapping("/area/selectAreas.do")
    public Map<String, Object> selectAreas() {
        return CodeEnvelope.success(query.selectAreas()).toMap();
    }

    @GetMapping("/area/selectAreaByParentCodes.do")
    public Map<String, Object> selectAreaByParentCodes() {
        return CodeEnvelope.success(query.selectAreaByParentCodes()).toMap();
    }

    @GetMapping("/areaRelate/selectAreaDeviceRelateByAreaId.do")
    public Map<String, Object> selectAreaDeviceRelateByAreaId(@RequestParam("areaId") String areaId) {
        return CodeEnvelope.success(query.selectAreaDeviceRelateByAreaId(areaId)).toMap();
    }

    @GetMapping("/monnitor/selectWaterCellByCode.do")
    public Map<String, Object> selectWaterCellByCode(@RequestParam("code") String code) {
        return CodeEnvelope.success(query.selectWaterCellByCode(code)).toMap();
    }

    @GetMapping("/monnitor/selectAll.do")
    public Map<String, Object> selectWaterCellsAll() {
        return CodeEnvelope.success(query.selectWaterCellsAll()).toMap();
    }

    @GetMapping("/monnitor/selectMonitorAll.do")
    public Map<String, Object> selectMonitorAll(@RequestParam("paras") String paras,
                                                @RequestParam("paras2") String paras2) {
        List<String> types = MonitorAggregateService.parseDeviceTypes(paras);
        List<List<String>> groups = MonitorAggregateService.parseCodeGroups(paras2, types.size());
        if (types.isEmpty() || groups.size() != types.size()) {
            return CodeEnvelope.failed("paras 与 paras2 数量不匹配，无法按类型取数").toMap();
        }
        return CodeEnvelope.success(aggregate.selectMonitorAll(types, groups)).toMap();
    }

    @GetMapping("/monnitor/selectByDeviceTypeAndPrentCode.do")
    public Map<String, Object> selectWaterCellsByTypeAndParentCode(
            @RequestParam("deviceType") String deviceType,
            @RequestParam("parentCode") String parentCode) {
        return CodeEnvelope.success(
                query.selectWaterCellsByTypeAndParentCode(deviceType, parentCode)).toMap();
    }

    @GetMapping("/monnitor/selectWorksByCode.do")
    public Map<String, Object> selectWorksByCode(@RequestParam("code") String code) {
        return CodeEnvelope.success(query.selectWorksByCode(code)).toMap();
    }

    @GetMapping("/monnitor/selectPressPointByDeviceTypeAndPrentCode.do")
    public Map<String, Object> selectPressPointByTypeAndParentCode(
            @RequestParam("deviceType") String deviceType,
            @RequestParam("parentCode") String parentCode) {
        return CodeEnvelope.success(
                query.selectPressPointByTypeAndParentCode(deviceType, parentCode)).toMap();
    }

    @GetMapping("/monnitor/selectPressPointByCode.do")
    public Map<String, Object> selectPressPointByCode(@RequestParam("code") String code) {
        return CodeEnvelope.success(query.selectPressPointByCode(code)).toMap();
    }

    @GetMapping("/monnitor/selectAllPressPoints.do")
    public Map<String, Object> selectAllPressPoints() {
        return CodeEnvelope.success(query.selectAllPressPoints()).toMap();
    }

    @GetMapping("/monnitor/selectAllWaterQuality.do")
    public Map<String, Object> selectAllWaterQuality() {
        return CodeEnvelope.success(query.selectAllWaterQuality()).toMap();
    }

    @GetMapping("/monnitor/selectPupmByDeviceTypeAndPrentCode.do")
    public Map<String, Object> selectPumpByTypeAndParentCode(
            @RequestParam("deviceType") String deviceType,
            @RequestParam("parentCode") String parentCode) {
        return CodeEnvelope.success(
                query.selectPumpByTypeAndParentCode(deviceType, parentCode)).toMap();
    }

    @GetMapping("/monnitor/selectAddChlorineByDeviceTypeAndPrentCode.do")
    public Map<String, Object> selectAddChlorine(
            @RequestParam("deviceType") String deviceType,
            @RequestParam("parentCode") String parentCode) {
        return CodeEnvelope.success(
                query.selectAddChlorineByParentCode(deviceType, parentCode)).toMap();
    }

    @GetMapping("/monnitor/selectPressureStationByDeviceTypeAndPrentCode.do")
    public Map<String, Object> selectPressureStationByTypeAndParentCode(
            @RequestParam("deviceType") String deviceType,
            @RequestParam("parentCode") String parentCode) {
        return CodeEnvelope.success(
                query.selectPressureStationByTypeAndParentCode(deviceType, parentCode)).toMap();
    }

    @GetMapping("/monnitor/selectCompStationMonitorByCode.do")
    public Map<String, Object> selectCompStationMonitorByCode(@RequestParam("code") String code) {
        return CodeEnvelope.success(query.selectCompStationMonitorByCode(code)).toMap();
    }

    @GetMapping("/monnitor/procedureUp_selectYunYing.do")
    public Map<String, Object> selectYunYing() {
        List<Map<String, Object>> rows = query.selectYunYing();
        if (rows == null) {
            return CodeEnvelope.failed("运营指标数据源未配置（需 L3_MONITOR_YUNYING_DB_*）").toMap();
        }
        return CodeEnvelope.success(rows).toMap();
    }

    @GetMapping("/bigUser/selectBigUserMonitorByAreaID.do")
    public Map<String, Object> selectBigUserMonitorByAreaId(@RequestParam("areaId") String areaId) {
        return CodeEnvelope.success(query.selectBigUserMonitorByAreaId(areaId)).toMap();
    }

    @GetMapping("/bigUser/selectBigUserMonitorByBigUserID.do")
    public Map<String, Object> selectBigUserMonitorByBigUserId(
            @RequestParam("bigUserID") String bigUserId) {
        return CodeEnvelope.success(query.selectBigUserMonitorByBigUserId(bigUserId)).toMap();
    }

    @GetMapping("/devicepara/selectMonitorParaByDeviceCodeAndParaIndex.do")
    public Map<String, Object> selectMonitorParaByDeviceCodeAndParaIndex(
            @RequestParam(value = "deviceCode", required = false) String deviceCode,
            @RequestParam(value = "paraIndex", required = false) Integer paraIndex) {
        List<Map<String, Object>> rows = query.selectMonitorParaByDeviceCodeAndParaIndex(deviceCode, paraIndex);
        if (rows.size() > 1) {
            return CodeEnvelope.failed("").toMap();
        }
        return CodeEnvelope.success(rows.isEmpty() ? null : rows.get(0)).toMap();
    }

    @GetMapping("/monitor/_selftest")
    public Map<String, Object> selftest() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dbBacked", dbBacked);
        data.put("service", "monitor-service");
        data.put("routeCount", ROUTES.size());
        data.put("time", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        data.put("hint", dbBacked
                ? "reading from real sjspipe via configured datasource"
                : "NO DATABASE: in-memory sample only (profile=test), DO NOT use as real data");
        if (jdbcQuery != null) {
            data.put("dialect", jdbcQuery.dialectReport());
        }
        return CodeEnvelope.success(data).toMap();
    }

    @GetMapping("/monitor/_routes")
    public Map<String, Object> routes() {
        return CodeEnvelope.success(new ArrayList<>(ROUTES)).toMap();
    }

    private static Map<String, Object> route(String path, String operationId, String params) {

        return route(path, operationId, params, "session");
    }

    private static Map<String, Object> route(String path, String operationId, String params, String identity) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("path", path);
        m.put("operationId", operationId);
        m.put("params", params);
        m.put("identity", identity);
        return m;
    }
}
