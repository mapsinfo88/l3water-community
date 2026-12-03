package com.l3water.system.web;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.system.alarmsetting.AlarmSettingQueryPort;

@RestController
public class AlarmSettingController {

    private static final Logger log = LoggerFactory.getLogger(AlarmSettingController.class);

    private final AlarmSettingQueryPort query;

    public AlarmSettingController(AlarmSettingQueryPort query) {
        this.query = query;
    }

    @RequestMapping({"/alarmSetting/selectAlarmSettingList", "/alarmSetting/selectAlarmSettingList.do",
            "/alarmSetting/selectAlarmSettingList.mvc"})
    public List<Map<String, Object>> selectAlarmSettingList() {
        return query.selectAll();
    }

    @RequestMapping({"/alarmSetting/getAlarmSettingById", "/alarmSetting/getAlarmSettingById.do",
            "/alarmSetting/getAlarmSettingById.mvc"})
    public Map<String, Object> getAlarmSettingById(@RequestParam Map<String, String> p) {
        Integer id = intOf(firstNonNull(p.get("alarmSettingId"), p.get("settingId")));
        if (id == null) {

            return new LinkedHashMap<>();
        }
        Map<String, Object> row = query.selectById(id);
        return row == null ? new LinkedHashMap<>() : row;
    }

    @PostMapping({"/alarmSetting/saveOrUpdateAlarmSetting", "/alarmSetting/saveOrUpdateAlarmSetting.do",
            "/alarmSetting/saveOrUpdateAlarmSetting.mvc"})
    public Map<String, Object> saveOrUpdateAlarmSetting(@RequestParam Map<String, String> p) {
        try {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("settingId", intOf(firstNonNull(p.get("settingId"), p.get("Setting_ID"))));
            a.put("alarmCode", firstNonNull(p.get("alarmCode"), p.get("Alarm_Code")));
            a.put("alarmName", firstNonNull(p.get("alarmName"), p.get("Alarm_Name")));
            a.put("alarmItem", firstNonNull(p.get("alarmItem"), p.get("Alarm_Item")));
            a.put("upperLimit", decimalOf(firstNonNull(p.get("upperLimit"), p.get("Upper_Limit"))));
            a.put("lowerLimit", decimalOf(firstNonNull(p.get("lowerLimit"), p.get("Lower_Limit"))));

            int num = a.get("settingId") == null ? query.insert(a) : query.updateSelective(a);
            return num > 0 ? success() : fail("操作失败！");
        } catch (Exception e) {
            log.warn("saveOrUpdateAlarmSetting 失败：{}", e.getMessage());
            return fail("操作失败！");
        }
    }

    @PostMapping({"/alarmSetting/daleteAlarmSetting", "/alarmSetting/daleteAlarmSetting.do",
            "/alarmSetting/daleteAlarmSetting.mvc"})
    public Map<String, Object> daleteAlarmSetting(@RequestParam Map<String, String> p) {
        String raw = p.get("settingIdString");
        if (raw == null || raw.isBlank()) {
            return fail("没有选择记录！");
        }
        try {
            List<Integer> ids = new ArrayList<>();
            for (String s : raw.split(",")) {
                Integer v = intOf(s);
                if (v != null) {
                    ids.add(v);
                }
            }
            if (ids.isEmpty()) {
                return fail("没有选择记录！");
            }
            int num = query.deleteByIds(ids);
            return num > 0 ? success() : fail("删除失败！");
        } catch (Exception e) {
            log.warn("daleteAlarmSetting 失败：{}", e.getMessage());
            return fail("删除失败！");
        }
    }

    private static Map<String, Object> success() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("result", "success");
        return m;
    }

    private static Map<String, Object> fail(String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("result", "fail");
        m.put("message", message);
        return m;
    }

    private static String firstNonNull(String a, String b) {
        return a != null && !a.isEmpty() ? a : b;
    }

    private static Integer intOf(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static BigDecimal decimalOf(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
