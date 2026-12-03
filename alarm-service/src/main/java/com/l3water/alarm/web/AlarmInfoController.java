package com.l3water.alarm.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.alarm.alarminfo.AlarmInfoQueryPort;

@RestController
public class AlarmInfoController {

    private final AlarmInfoQueryPort query;

    public AlarmInfoController(AlarmInfoQueryPort query) {
        this.query = query;
    }

    @RequestMapping({"/alarm/selectAlarmInfoByMaxTime", "/alarm/selectAlarmInfoByMaxTime.do",
            "/alarm/selectAlarmInfoByMaxTime.mvc",

            "/alarm/aggregate/latest", "/alarm/aggregate/latest.do", "/alarm/aggregate/latest.mvc"})
    public Map<String, Object> selectAlarmInfoByMaxTime() {
        List<Map<String, Object>> list = query.selectByMaxTime();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", 0);
        m.put("msg", "");
        m.put("data", list);
        return m;
    }
}
