package com.l3water.dispatch.web;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.dispatch.query.DispatchQueryPort;
import com.l3water.dispatch.report.MonthReportXls;

@RestController
public class DispatchReportController {

    private static final String XLS = "application/vnd.ms-excel";

    private final DispatchQueryPort query;

    @Autowired
    public DispatchReportController(DispatchQueryPort query) {
        this.query = query;
    }

    @RequestMapping({"/dispatchReport/report/users", "/dispatchReport/report/users.do",
            "/dispatchReport/report/users.mvc"})
    public List<Map<String, Object>> reportUsers() {
        return query.selectReportUsers();
    }

    @RequestMapping({"/dispatchReport/report/repair/info", "/dispatchReport/report/repair/info.do",
            "/dispatchReport/report/repair/info.mvc"})
    public Map<String, Object> repairInfo(@RequestParam(value = "startTime", required = false) String startTime,
                                          @RequestParam(value = "endTime", required = false) String endTime,
                                          @RequestParam(value = "userId", required = false) String userId,
                                          @RequestParam(value = "userName", required = false) String userName) {
        Map<String, Object> m = query.selectRepairMonthReport(startTime, endTime, userId);

        Map<String, Object> out = m == null ? emptyRepairStats() : new LinkedHashMap<>(m);

        out.put("startTime", startTime);
        out.put("endTime", endTime);
        out.put("reportUser", userName);
        out.put("reportDate", new SimpleDateFormat("yyyy年MM月dd日").format(new Date()));
        return out;
    }

    private static Map<String, Object> emptyRepairStats() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (String k : REPAIR_STAT_KEYS) {
            m.put(k, 0);
        }
        return m;
    }

    private static Map<String, Object> emptyStopWaterStats() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (String k : STOP_WATER_STAT_KEYS) {
            m.put(k, 0);
        }
        return m;
    }

    private static final String[] REPAIR_STAT_KEYS = {
            "totalCount1", "countByDiameter1", "countByDiameter2",
            "countByMateial", "countByMateia2", "countByMateia3", "countByMateia4", "countByMateia5", "countByMateia6",
            "countByMaterial", "countByMaterial2", "countByMaterial3", "countByMaterial4", "countByMaterial5",
            "countByMaterial6",
            "countByReason1", "countByReason2", "countByReason3", "countByReason4", "countByReason5",
            "countByReason6", "countByReason7", "countByReason8", "countByReason9"};

    private static final String[] STOP_WATER_STAT_KEYS = {
            "totalCount1", "totalCount2", "totalCount3", "totalCount4",
            "countByArea1", "countByArea2", "countByArea3", "countByArea4",
            "countByArea5", "countByArea6", "countByArea7", "countByArea8",
            "countByLastHour1", "countByLastHour2", "countByLastHour3", "countByLastHour4",
            "countByReason1", "countByReason2", "countByReason3", "countByReason4", "countByReason5",
            "countByReason6"};

    @RequestMapping({"/dispatchReport/report/repair/download", "/dispatchReport/report/repair/download.do",
            "/dispatchReport/report/repair/download.mvc"})
    public ResponseEntity<byte[]> repairDownload(
            @RequestParam(value = "startTime", required = false) String startTime,
            @RequestParam(value = "endTime", required = false) String endTime,
            @RequestParam(value = "userId", required = false) String userId) throws Exception {
        Map<String, Object> m = query.selectRepairMonthReport(startTime, endTime, userId);
        if (m == null) {

            return ResponseEntity.ok().build();
        }
        Map<String, Object> data = new LinkedHashMap<>(m);
        data.put("startTime", startTime);
        data.put("endTime", endTime);
        data.put("reportUser", query.selectUserNameById(userId));
        data.put("reportDate", new SimpleDateFormat("yyyy年MM月dd日").format(new Date()));
        byte[] body = MonthReportXls.fill("/report/templateQX.xls", data);
        return xls("抢修月报(" + startTime + "至" + endTime + ").xls", body);
    }

    @RequestMapping({"/dispatchReport/report/stopWater/info", "/dispatchReport/report/stopWater/info.do",
            "/dispatchReport/report/stopWater/info.mvc"})
    public Map<String, Object> stopWaterInfo(@RequestParam(value = "startTime", required = false) String startTime,
                                             @RequestParam(value = "endTime", required = false) String endTime,
                                             @RequestParam(value = "userId", required = false) String userId,
                                             @RequestParam(value = "userName", required = false) String userName) {
        Map<String, Object> m = query.selectStopWaterMonthReport(startTime, endTime, userId);

        Map<String, Object> out = m == null ? emptyStopWaterStats() : new LinkedHashMap<>(m);
        out.put("startTime", startTime);
        out.put("endTime", endTime);
        out.put("reportUser", userName);
        out.put("reportDate", new SimpleDateFormat("yyyy年MM月dd日").format(new Date()));
        return out;
    }

    @RequestMapping({"/dispatchReport/report/stopWater/download", "/dispatchReport/report/stopWater/download.do",
            "/dispatchReport/report/stopWater/download.mvc"})
    public ResponseEntity<byte[]> stopWaterDownload(
            @RequestParam(value = "startTime", required = false) String startTime,
            @RequestParam(value = "endTime", required = false) String endTime,
            @RequestParam(value = "userId", required = false) String userId) throws Exception {
        Map<String, Object> m = query.selectStopWaterMonthReport(startTime, endTime, userId);
        if (m == null) {

            return ResponseEntity.ok().build();
        }
        Map<String, Object> data = new LinkedHashMap<>(m);
        data.put("startTime", startTime);
        data.put("endTime", endTime);
        data.put("reportUser", query.selectUserNameById(userId));
        data.put("reportDate", new SimpleDateFormat("yyyy年MM月dd日").format(new Date()));
        byte[] body = MonthReportXls.fill("/report/templateTS.xls", data);
        return xls("停水月报(" + startTime + "至" + endTime + ").xls", body);
    }

    private static ResponseEntity<byte[]> xls(String fileName, byte[] body) {
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.parseMediaType(XLS));
        h.set(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"report.xls\"; filename*=UTF-8''" + encoded);
        h.setContentLength(body.length);
        return new ResponseEntity<>(body, h, org.springframework.http.HttpStatus.OK);
    }
}
