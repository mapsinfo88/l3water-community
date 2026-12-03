package com.l3water.monitor.web;

import com.l3water.monitor.query.MonitorQueryPort;
import com.l3water.monitor.query.PageData;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MonitorHistoryController {

    private final MonitorQueryPort query;

    public MonitorHistoryController(MonitorQueryPort query) {
        this.query = query;
    }

    @GetMapping("/monnitor/selectWellSinglByCodeAndTime.do")
    public Map<String, Object> selectWellSinglByCodeAndTime(@RequestParam String code,
            @RequestParam String startTime, @RequestParam String endTime, @RequestParam String fieldName) {
        Timestamp[] range = parseRange(startTime, endTime);
        if (range == null) {
            return CodeEnvelope.failed("时间格式转换发生异常！").toMap();
        }
        String tagName = query.resolveTagNameByCnName(code, fieldName);
        return CodeEnvelope.success(single("datas",
                tagName == null ? List.of() : query.selectCurveByTagName(code, tagName, range[0], range[1]))).toMap();
    }

    @GetMapping("/monnitor/selectWellTwoByCodeAndTime.do")
    public Map<String, Object> selectWellTwoByCodeAndTime(@RequestParam String code,
            @RequestParam String startTime, @RequestParam String endTime,
            @RequestParam String twoFieldName) {
        Timestamp[] range = parseRange(startTime, endTime);
        if (range == null) {
            return CodeEnvelope.failed("时间格式转换发生异常！").toMap();
        }
        return CodeEnvelope.success(dualSeries(code, range, twoFieldName.split(","))).toMap();
    }

    @GetMapping("/monnitor/selectWorksByCodeAndTime.do")
    public Map<String, Object> selectWorksByCodeAndTime(@RequestParam String code,
            @RequestParam String startTime, @RequestParam String endTime,
            @RequestParam String twoFieldName) {
        Timestamp[] range = parseRange(startTime, endTime);
        if (range == null) {
            return CodeEnvelope.failed("时间格式转换发生异常！").toMap();
        }
        return CodeEnvelope.success(dualSeries(code, range, twoFieldName.split(","))).toMap();
    }

    @GetMapping("/monnitor/selectWorkSinglByCodeAndTime.do")
    public Map<String, Object> selectWorkSinglByCodeAndTime(@RequestParam String code,
            @RequestParam String startTime, @RequestParam String endTime,
            @RequestParam(required = false) String fieldName, @RequestParam Integer paraIndex) {
        return singleFieldCurve(code, startTime, endTime, paraIndex);
    }

    @GetMapping("/monnitor/selectPumpSinglByCodeAndTime.do")
    public Map<String, Object> selectPumpSinglByCodeAndTime(@RequestParam String code,
            @RequestParam String startTime, @RequestParam String endTime,
            @RequestParam(required = false) String fieldName, @RequestParam Integer paraIndex) {
        return singleFieldCurve(code, startTime, endTime, paraIndex);
    }

    @GetMapping("/monnitor/selectAddChlorineSinglByCodeAndTime.do")
    public Map<String, Object> selectAddChlorineSinglByCodeAndTime(@RequestParam String code,
            @RequestParam String startTime, @RequestParam String endTime,
            @RequestParam(required = false) String fieldName, @RequestParam Integer paraIndex) {
        return singleFieldCurve(code, startTime, endTime, paraIndex);
    }

    @GetMapping("/monnitor/selectPressureStationSinglByCodeAndTime.do")
    public Map<String, Object> selectPressureStationSinglByCodeAndTime(@RequestParam String code,
            @RequestParam String startTime, @RequestParam String endTime,
            @RequestParam(required = false) String fieldName, @RequestParam Integer paraIndex) {
        return singleFieldCurve(code, startTime, endTime, paraIndex);
    }

    @GetMapping("/monnitor/selectCompStationSinglByCodeAndTime.do")
    public Map<String, Object> selectCompStationSinglByCodeAndTime(@RequestParam String code,
            @RequestParam String startTime, @RequestParam String endTime,
            @RequestParam(required = false) String fieldName, @RequestParam Integer paraIndex) {
        return singleFieldCurve(code, startTime, endTime, paraIndex);
    }

    @GetMapping("/monnitor/selectPressPointByCodeAndTime.do")
    public Map<String, Object> selectPressPointByCodeAndTime(@RequestParam String code,
            @RequestParam String startTime, @RequestParam String endTime) {
        Timestamp[] range = parseRange(startTime, endTime);
        if (range == null) {
            return CodeEnvelope.failed("时间格式转换发生异常！").toMap();
        }
        String tagName = query.resolveTagNameByIndex(code, 1);
        return CodeEnvelope.success(single("press",
                tagName == null ? List.of() : query.selectCurveByTagName(code, tagName, range[0], range[1]))).toMap();
    }

    @GetMapping("/bigUser/selectBigUserMonitorSinglByCodeAndTime.do")
    public Map<String, Object> selectBigUserMonitorSinglByCodeAndTime(@RequestParam String bigUserID,
            @RequestParam String startTime, @RequestParam String endTime, @RequestParam String fieldName) {
        Timestamp[] range = parseRange(startTime, endTime);
        if (range == null) {
            return CodeEnvelope.failed("时间格式转换发生异常！").toMap();
        }

        if (!isBigUserField(fieldName)) {
            return CodeEnvelope.success(single("datas", List.of())).toMap();
        }
        return CodeEnvelope.success(single("datas",
                query.selectBigUserCurve(bigUserID, fieldName, range[0], range[1]))).toMap();
    }

    private static boolean isBigUserField(String f) {
        return "flow".equals(f) || "totalFlow".equals(f) || "press".equals(f) || "address".equals(f);
    }

    @GetMapping("/monnitor/selectWellByCodeAndTimePage.do")
    public Map<String, Object> selectWellByCodeAndTimePage(@RequestParam String code,
            @RequestParam String startTime, @RequestParam String endTime,
            @RequestParam long pageNo, @RequestParam(name = "PageSize") long pageSize) {
        Timestamp[] range = parseRange(startTime, endTime);
        if (range == null) {
            return CodeEnvelope.failed("时间格式转换发生异常！").toMap();
        }
        return CodeEnvelope.success(
                query.selectWellHistoryPage(code, range[0], range[1], normPage(pageNo), normSize(pageSize)).toMap()).toMap();
    }

    @GetMapping("/monnitor/selectWorksByCodeAndTimePage.do")
    public Map<String, Object> selectWorksByCodeAndTimePage(@RequestParam String code,
            @RequestParam String startTime, @RequestParam String endTime,
            @RequestParam long pageNo, @RequestParam(name = "PageSize") long pageSize) {
        Timestamp[] range = parseRange(startTime, endTime);
        if (range == null) {
            return CodeEnvelope.failed("时间格式转换发生异常！").toMap();
        }
        return CodeEnvelope.success(
                query.selectWorksHistoryPage(code, range[0], range[1], normPage(pageNo), normSize(pageSize)).toMap()).toMap();
    }

    @GetMapping("/monnitor/selectPressPointByCodeAndTimePage.do")
    public Map<String, Object> selectPressPointByCodeAndTimePage(@RequestParam String code,
            @RequestParam String startTime, @RequestParam String endTime,
            @RequestParam long pageNo, @RequestParam(name = "PageSize") long pageSize) {
        Timestamp[] range = parseRange(startTime, endTime);
        if (range == null) {
            return CodeEnvelope.failed("时间格式转换发生异常！").toMap();
        }
        return CodeEnvelope.success(
                query.selectPressPointHistoryPage(code, range[0], range[1], normPage(pageNo), normSize(pageSize)).toMap()).toMap();
    }

    @GetMapping("/bigUser/selectBigUserMonitorByCodeAndTimePage.do")
    public Map<String, Object> selectBigUserMonitorByCodeAndTimePage(@RequestParam String bigUserID,
            @RequestParam String startTime, @RequestParam String endTime,
            @RequestParam long pageNo, @RequestParam(name = "PageSize") long pageSize) {
        Timestamp[] range = parseRange(startTime, endTime);
        if (range == null) {
            return CodeEnvelope.failed("时间格式转换发生异常！").toMap();
        }
        return CodeEnvelope.success(
                query.selectBigUserHistoryPage(bigUserID, range[0], range[1], normPage(pageNo), normSize(pageSize)).toMap()).toMap();
    }

    private Map<String, Object> singleFieldCurve(String code, String startTime, String endTime, Integer paraIndex) {
        Timestamp[] range = parseRange(startTime, endTime);
        if (range == null) {
            return CodeEnvelope.failed("时间格式转换发生异常！").toMap();
        }
        String tagName = paraIndex == null ? null : query.resolveTagNameByIndex(code, paraIndex);
        return CodeEnvelope.success(single("datas",
                tagName == null ? List.of() : query.selectCurveByTagName(code, tagName, range[0], range[1]))).toMap();
    }

    private Map<String, Object> dualSeries(String code, Timestamp[] range, String[] fields) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < fields.length; i++) {
            String tagName = query.resolveTagNameByCnName(code, fields[i].trim());
            data.put("data" + i, tagName == null
                    ? List.of() : query.selectCurveByTagName(code, tagName, range[0], range[1]));
        }
        return data;
    }

    private static Map<String, Object> single(String key, List<List<Object>> points) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(key, points);
        return m;
    }

    private static Timestamp[] parseRange(String startTime, String endTime) {
        try {
            DateTimeFormatter f = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
            LocalDateTime s = LocalDateTime.parse(startTime.trim(), f);
            LocalDateTime e = LocalDateTime.parse(endTime.trim(), f);
            return new Timestamp[]{Timestamp.valueOf(s), Timestamp.valueOf(e)};
        } catch (DateTimeParseException | NullPointerException ex) {
            return null;
        }
    }

    private static long normPage(long pageNo) {
        return pageNo < 1 ? 1 : pageNo;
    }

    private static long normSize(long pageSize) {

        return pageSize < 1 ? 1 : pageSize;
    }
}
