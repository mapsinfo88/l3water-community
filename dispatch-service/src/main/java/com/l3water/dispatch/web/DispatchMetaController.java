package com.l3water.dispatch.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DispatchMetaController {

    private static final List<String> ROUTES = List.of(

            "/event/locationEventAddr", "/event/doRegEvent", "/event/doNotRegEvent", "/event/reportEvent",

            "/alarmInfo/makeEvent", "/alarmInfo/doFile",

            "/dispatchReport/report/users",
            "/dispatchReport/report/repair/info", "/dispatchReport/report/repair/download",
            "/dispatchReport/report/stopWater/info", "/dispatchReport/report/stopWater/download",

            "/workLeak/{makeLeakTask,acceptLeakTask,refuseLeakTask,submitLeakMobile,finishLeakMobile,finishLeakTask}",
            "/workEquip/{makeEquipTask,acceptEquipTask,refuseEquipTask,submitEquipMobile,finishEquipMobile,finishEquipTask}",
            "/workRepair/{makeRepairTask,acceptRepairTask,refuseRepairTask,submitRepairMobile,finishRepairMobile,finishRepairTask}",
            "/workIllRunWater/{makeIllRunWaterTask,acceptIllRunWaterTask,refuseIllRunWaterTask,submitIllRunWaterMobile,finishIllRunWaterMobile,finishIllRunWaterTask}",
            "/workLocation/{makeLocationTask,acceptLocationTask,refuseLocationTask,submitLocationMobile,finishLocationMobile,finishLocationTask}",
            "/workWaterSupply/{makeWaterSupplyTask,acceptWaterSupplyTask,refuseWaterSupplyTask,submitWaterSupplyMobile,finishWaterSupplyMobile,finishWaterSupplyTask}",

            "/workLeak/{listPage,detail}",
            "/workEquip/{listPage,detail}",
            "/workRepair/{listPage,detail}",
            "/workIllRunWater/{listPage,detail}",
            "/workLocation/{listPage,detail}",
            "/workWaterSupply/{listPage,detail}");

    private static final List<String> NOT_MIGRATED = List.of(
            "/work*/go2Page1  -> ModelAndView(dispatch/xxx/page1.jsp)",
            "/work*/getDetailById -> ModelAndView(dispatch/work*Detail.jsp)",
            "/work*/getWork*List -> ModelAndView(dispatch/work*.jsp)",
            "/eventWork/getWork*List (6 条) -> 同上，都是 jqGrid 页面");

    @RequestMapping({"/dispatch/_routes", "/dispatch/_routes.do", "/dispatch/_routes.mvc"})
    public Map<String, Object> routes() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", "dispatch-service");
        data.put("routeCount", ROUTES.size());
        data.put("businessCount", 11 + 36 + 12);
        data.put("wire", "裸数组/裸对象/直写纯文本/result-message/xls 五种形态并存（照老系统），包络仅用于 401 与本表");
        data.put("routes", new ArrayList<>(ROUTES));
        data.put("notMigratedPageEndpoints", new ArrayList<>(NOT_MIGRATED));
        data.put("flowEngine", "全部走 bpm-adapter(8186)，本服务不直接写 ACT_* 表");
        return CodeEnvelope.success(data).toMap();
    }
}
