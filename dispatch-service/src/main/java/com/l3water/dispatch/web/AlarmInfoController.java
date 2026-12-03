package com.l3water.dispatch.web;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.dispatch.query.DispatchQueryPort;

@RestController
public class AlarmInfoController {

    private final DispatchQueryPort query;

    @Autowired
    public AlarmInfoController(DispatchQueryPort query) {
        this.query = query;
    }

    @PostMapping({"/alarmInfo/makeEvent", "/alarmInfo/makeEvent.do", "/alarmInfo/makeEvent.mvc"})
    public String makeEvent(@RequestParam(value = "selectedId", required = false) String selectedId,
                            @RequestAttribute(name = "l3.user", required = false) String operator) {
        List<String> ids = splitIds(selectedId);
        if (ids.isEmpty()) {

            return failJson("未选择报警记录");
        }
        try {
            List<Map<String, Object>> alarms = query.selectAlarmInfoByIds(ids);
            Date now = new Date();
            for (Map<String, Object> alarm : alarms) {
                String eventDes = str(alarm.get("Alarm_Name")) + "的" + str(alarm.get("Alarm_Item"))
                        + "超出范围(" + str(alarm.get("Alarm_Value")) + ")";
                Map<String, Object> event = new LinkedHashMap<>();
                event.put("eventId", uuid16());
                event.put("eventDes", eventDes);
                event.put("eventAddr", alarm.get("Alarm_Name"));
                event.put("createTime", now);
                event.put("sourceId", "1");
                event.put("isReg", 0);
                event.put("patroresultId", operator);
                query.insertEvent(event);
            }

            query.updateAlarmStatus(ids, 2);
            return okJson();
        } catch (Exception e) {
            return failJson("异常");
        }
    }

    @PostMapping({"/alarmInfo/doFile", "/alarmInfo/doFile.do", "/alarmInfo/doFile.mvc"})
    public String doFile(@RequestParam(value = "selectedId", required = false) String selectedId) {
        List<String> ids = splitIds(selectedId);
        if (ids.isEmpty()) {
            return failJson("未选择报警记录");
        }
        try {
            query.updateAlarmStatus(ids, 1);
            return okJson();
        } catch (Exception e) {
            return failJson("异常");
        }
    }

    private static List<String> splitIds(String s) {
        List<String> ids = new ArrayList<>();
        if (s == null) {
            return ids;
        }
        for (String p : s.split(",")) {
            String t = p.trim();
            if (!t.isEmpty()) {

                try {
                    Long.parseLong(t);
                    ids.add(t);
                } catch (NumberFormatException ignore) {

                }
            }
        }
        return ids;
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static String uuid16() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    private static String okJson() {
        return "{\"result\":\"success\"}";
    }

    private static String failJson(String message) {
        return "{\"result\":\"fail\",\"message\":\"" + message + "\"}";
    }
}
