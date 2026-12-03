package com.l3water.file.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class FileMetaController {

    private static final List<String> ROUTES = List.of(
            "/question/insertQuestion",
            "/question/insertSelective",
            "/question/updateQuestionByQuestion_ID",
            "/question/selectQuestionByStateOrTime",
            "/question/selectCountsGroupByStateOrTime",
            "/question/selectQuestionByStateOrTimePage",
            "/attachment/baiduUpload",
            "/attachment/upload",
            "/attachment/selectByObjectidAndLayerName",
            "/attachment/deleteByPrimaryKey",

            "/attachment/download");

    private static final List<String> NEW_ENDPOINTS = List.of(
            "/attachment/download -> 老系统靠 war 静态目录直出 /fileUpload/**，切割后没有 war，"
                    + "这条补位（部署方若用 nginx 直出存储目录可不用它）");

    @RequestMapping({"/file/_routes", "/file/_routes.do", "/file/_routes.mvc"})
    public Map<String, Object> routes() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", "file-service");
        data.put("routeCount", ROUTES.size());
        data.put("businessCount", ROUTES.size());
        data.put("wire", "第 6 种信封：{code, msg, data}，code 是整数（0 成功 / 1 失败），不是 {result,message}");
        data.put("routes", new ArrayList<>(ROUTES));
        data.put("datasources", Map.of(
                "question", "sjspipe（sjs 账号）",
                "attachment", "productdata（scada 账号，老 vdms.productdata）"));
        data.put("blocked", List.of());
        data.put("newEndpoints", new ArrayList<>(NEW_ENDPOINTS));
        return CodeEnvelope.success(data).toMap();
    }
}
