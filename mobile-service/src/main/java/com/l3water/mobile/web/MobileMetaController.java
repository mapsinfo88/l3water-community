package com.l3water.mobile.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MobileMetaController {

    private static final List<String> ROUTES = List.of(
            "GET  /mobile/tasks",
            "GET  /mobile/me",
            "POST /mobile/sync/submit",
            "POST /mobile/reports");

    @Value("${server.port:8193}")
    private int port;

    @RequestMapping({"/mobile/_routes", "/mobile/_routes.do", "/mobile/_routes.mvc"})
    public Map<String, Object> routes() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", "mobile-service");
        data.put("port", port);
        data.put("routeCount", ROUTES.size());
        data.put("businessCount", ROUTES.size());
        data.put("wire", "第 6 种信封 {code,msg,data}，code 为整数 0");
        data.put("auth", "全部需 Bearer token；userId 取自 token.sub，不接受客户端传参");
        data.put("routes", new ArrayList<>(ROUTES));
        data.put("whereAreTheOthers", List.of(
                "管网图层 pipeLines/pipePoints -> gis-service(8190) /vdms/gis/**（裸 GeoJSON，非本信封）",
                "单域任务提交 go2LeakMobileTask / go2EquipMobileTask -> leak(8184) / equip(8188)",
                "巡检轨迹与签到 saveRoutingXys / signIn_routing -> routing-service(8185)",
                "监测数据 device/area -> monitor-service(8182)；告警 -> alarm-service(8183)",
                "文件上传 -> file-service(8191)；登录 -> auth-portal(8181)",
                "事件上报附件 -> file-service(8191) /attachment/mobileUpload，元数据由 dispatch /event/reportEvent 落库"));
        data.put("notes", List.of(
                "本服务不写业务表、不碰 BPM，只做聚合查询与批量转发",
                "taskType 工单线：0 测漏 / 1 抢修 / 2 停水 / 3 设施维护 / 4 漏点定位 / 6 违规用水",
                "taskType 计划线：7 测漏计划 / 8 设施维护计划 / 9 巡检计划",
                "批量上送往各域转发，路由表见 application.yml 的 mobile.routes",
                "工单线为二段式：action=submit 走 submitXxxMobile（只改库），action=finish 走 finishXxxMobile（置完成并推 BPM）"));
        return CodeEnvelope.success(data).toMap();
    }
}
