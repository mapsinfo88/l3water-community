package com.l3water.system.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SystemMetaController {

    private static final List<String> ROUTES = List.of(
            "/alarmSetting/getAlarmSettingById",
            "/alarmSetting/saveOrUpdateAlarmSetting",
            "/alarmSetting/daleteAlarmSetting",

            "/alarmSetting/selectAlarmSettingList");

    private static final List<String> NOT_MIGRATED = List.of(
            "/alarmSetting/getAlarmList -> ModelAndView(system/alarmSetting.jsp)",
            "/sysMenu/getSysMenuList -> ModelAndView（菜单管理页）",
            "/system/go2System -> ModelAndView（系统设置页）",
            "/system/go2Alarm -> ModelAndView（报警设置页）",
            "/role/form -> 老 war 里已断链（无处理器），不迁");

    @RequestMapping({"/system/_routes", "/system/_routes.do", "/system/_routes.mvc"})
    public Map<String, Object> routes() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", "system-service");
        data.put("routeCount", ROUTES.size());
        data.put("businessCount", ROUTES.size());
        data.put("wire", "两种形态：getAlarmSettingById 与 selectAlarmSettingList 是**裸 JSON**（对象/数组，无 result/code），"
                + "另两条写接口是 {result,message}。照老系统，不统一。");
        data.put("routes", new ArrayList<>(ROUTES));
        data.put("notMigratedPageEndpoints", new ArrayList<>(NOT_MIGRATED));
        return CodeEnvelope.success(data).toMap();
    }
}
