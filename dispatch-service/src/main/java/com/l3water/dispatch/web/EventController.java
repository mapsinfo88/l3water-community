package com.l3water.dispatch.web;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.dispatch.query.DispatchQueryPort;

@RestController
public class EventController {

    private static final Logger log = LoggerFactory.getLogger(EventController.class);

    private static final List<String> EVENT_SOURCES = List.of("1", "2", "3", "4");

    private final DispatchQueryPort query;

    @Autowired
    public EventController(DispatchQueryPort query) {
        this.query = query;
    }

    @PostMapping({"/event/locationEventAddr", "/event/locationEventAddr.do", "/event/locationEventAddr.mvc"})
    public String locationEventAddr(@RequestParam(value = "eventId", required = false) String eventId,
                                    @RequestParam(value = "x", required = false) String x,
                                    @RequestParam(value = "y", required = false) String y,
                                    @RequestParam(value = "eventReason", required = false) String eventReason,
                                    HttpServletRequest request) {
        if (isBlank(eventId) || isBlank(x) || isBlank(y)) {
            return failJson("参数有误");
        }
        try {
            int n = query.updateEventAddr(eventId, Double.parseDouble(x), Double.parseDouble(y));
            if (n <= 0) {
                return failJson("操作失败");
            }

            writeAudit(request, eventId, "LOCATE", null, eventReason);
            return okJson();
        } catch (Exception e) {
            return failJson("异常");
        }
    }

    @PostMapping({"/event/doRegEvent", "/event/doRegEvent.do", "/event/doRegEvent.mvc"})
    public String doRegEvent(@RequestParam(value = "eventIdString", required = false) String eventIdString,
                             @RequestParam(value = "eventLevel", required = false) String eventLevel,
                             @RequestParam(value = "eventReason", required = false) String eventReason,
                             @RequestParam(value = "limitTime", required = false) String limitTime,
                             @RequestParam(value = "sendType", required = false) String sendType,
                             HttpServletRequest request) {
        return changeRegState(eventIdString, 1, eventLevel, eventReason, limitTime, sendType, request);
    }

    @PostMapping({"/event/doNotRegEvent", "/event/doNotRegEvent.do", "/event/doNotRegEvent.mvc"})
    public String doNotRegEvent(@RequestParam(value = "eventIdString", required = false) String eventIdString,
                                @RequestParam(value = "eventLevel", required = false) String eventLevel,
                                @RequestParam(value = "eventReason", required = false) String eventReason,
                                @RequestParam(value = "limitTime", required = false) String limitTime,
                                @RequestParam(value = "sendType", required = false) String sendType,
                                HttpServletRequest request) {
        return changeRegState(eventIdString, -1, eventLevel, eventReason, limitTime, sendType, request);
    }

    private String changeRegState(String eventIdString, int isReg, String eventLevel,
                                  String eventReason, String limitTime, String sendType,
                                  HttpServletRequest request) {
        if (isBlank(eventIdString)) {
            return "error";
        }
        List<String> ids = new ArrayList<>();
        for (String s : eventIdString.split(",")) {
            if (!isBlank(s)) {
                ids.add(s.trim());
            }
        }
        if (ids.isEmpty()) {
            return "error";
        }
        Map<String, Object> extra = new HashMap<>();
        extra.put("eventLevel", eventLevel);
        extra.put("eventReason", eventReason);
        extra.put("sendType", sendType);

        if (!isBlank(limitTime)) {
            try {
                extra.put("limitTime", Integer.valueOf(limitTime.trim()));
            } catch (NumberFormatException ignore) {

            }
        }
        int n;
        try {
            n = query.updateEventRegState(ids, isReg, new Date(), extra);
        } catch (Exception e) {
            return "error";
        }
        if (n <= 0) {
            return "error";
        }

        try {
            String action = isReg == 1 ? "REG" : "NOT_REG";
            Integer toState = isReg;
            for (String id : ids) {
                writeAudit(request, id, action, toState, eventReason);
            }
        } catch (Exception ignore) {

        }
        return "success";
    }

    @PostMapping({"/event/reportEvent", "/event/reportEvent.do", "/event/reportEvent.mvc"})
    public String reportEvent(@RequestParam(value = "eventDes", required = false) String eventDes,
                              @RequestParam(value = "eventAddr", required = false) String eventAddr,
                              @RequestParam(value = "eventAddrX", required = false) String eventAddrX,
                              @RequestParam(value = "eventAddrY", required = false) String eventAddrY,
                              @RequestParam(value = "batchNum", required = false) String batchNum,
                              @RequestParam(value = "userId", required = false) String userId,
                              @RequestParam(value = "fileNames", required = false) String fileNames,
                              @RequestParam(value = "videoFileNames", required = false) String videoFileNames,
                              @RequestParam(value = "sourceId", required = false) String sourceId,
                              @RequestParam(value = "eventReason", required = false) String eventReason) {
        if (isBlank(fileNames) && isBlank(videoFileNames)) {

            return failJson("fileNames不能为空");
        }
        String src = isBlank(sourceId) ? "4" : sourceId.trim();
        if (!EVENT_SOURCES.contains(src)) {
            return failJson("sourceId取值非法");
        }
        try {
            Date now = new Date();
            String eventId = uuid16();
            String newBatchNum = saveFiles(fileNames, userId, batchNum, now);

            if (!isBlank(videoFileNames)) {
                saveFiles(videoFileNames, userId, newBatchNum, now);
            }

            Map<String, Object> event = new LinkedHashMap<>();
            event.put("eventId", eventId);
            event.put("sourceId", src);
            event.put("eventDes", eventDes);
            event.put("eventAddr", eventAddr);
            event.put("eventAddrX", isBlank(eventAddrX) ? null : Double.valueOf(eventAddrX));
            event.put("eventAddrY", isBlank(eventAddrY) ? null : Double.valueOf(eventAddrY));
            event.put("createTime", now);
            event.put("isReg", 0);
            event.put("patroresultId", userId);
            event.put("batchNum", newBatchNum);
            event.put("eventReason", isBlank(eventReason) ? null : eventReason.trim());

            event.put("video", videoNamesForColumn(videoFileNames));
            query.insertEvent(event);

            query.insertEventReportRef(userId, eventId, now);
            return okJson("事件上报成功");
        } catch (Exception e) {
            return failJson("操作异常");
        }
    }

    @RequestMapping({"/event/listPage", "/event/listPage.do", "/event/listPage.mvc"})
    public Map<String, Object> listPage(@RequestParam(value = "keyword", required = false) String keyword,
                                        @RequestParam(value = "isReg", required = false) Integer isReg,
                                        @RequestParam(value = "sourceId", required = false) String sourceId,
                                        @RequestParam(value = "page", defaultValue = "1") int page,
                                        @RequestParam(value = "pageSize", defaultValue = "20") int pageSize) {
        try {
            int limit = pageSize > 0 ? pageSize : 20;
            int offset = (page > 0 ? page - 1 : 0) * limit;
            List<Map<String, Object>> dataList = query.selectEventList(keyword, isReg, sourceId, offset, limit);
            long total = query.countEventList(keyword, isReg, sourceId);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("dataList", dataList);
            data.put("total", total);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("code", 0);
            r.put("msg", "success");
            r.put("data", data);
            return r;
        } catch (DataAccessException e) {
            log.warn("事件列表查询失败：{}", e.getMostSpecificCause().getMessage());
            return listFail("这部分数据暂未接入或尚未导入");
        } catch (Exception e) {
            log.warn("事件列表查询失败：{}", e.getMessage());
            return listFail("列表加载失败，请稍后重试");
        }
    }

    /**
     * 异常原文（驱动报文、SQL 片段）只进日志，不返回给调用方。
     */
    private static Map<String, Object> listFail(String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", List.of());
        data.put("total", 0L);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", 1);
        r.put("msg", message);
        r.put("data", data);
        return r;
    }

    private static String videoNamesForColumn(String videoFileNames) {
        if (isBlank(videoFileNames)) {
            return null;
        }
        String names = videoFileNames.trim();
        if (names.length() > 255) {
            log.warn("上报视频文件名超过 event.Video 列宽（{}），只写 attachment", names.length());
            return null;
        }
        return names;
    }

    private String saveFiles(String fileNames, String userId, String batchNum, Date now) {
        String batch = isBlank(batchNum)
                ? new java.text.SimpleDateFormat("yyyyMMddHHmmss").format(now)
                : batchNum;
        String path = new java.text.SimpleDateFormat("yyyy/MM/dd").format(now) + "/" + batch + "/";

        if (isBlank(fileNames)) {
            return batch;
        }
        for (String raw : fileNames.split(",")) {
            String name = raw.trim();
            if (name.isEmpty()) {
                continue;
            }
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("id", uuid16());
            a.put("batchNum", batch);
            a.put("fileName", name);
            int dot = name.lastIndexOf('.');
            a.put("fileSuffixes", dot < 0 ? "" : name.substring(dot + 1));
            a.put("path", path);
            a.put("fromUser", userId);
            a.put("createTime", now);
            query.insertAttachment(a);
        }
        return batch;
    }

    private void writeAudit(HttpServletRequest request, String eventId, String action,
                            Integer toState, String reason) {
        try {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("eventId", eventId);
            a.put("action", action);
            a.put("fromState", null);
            a.put("toState", toState);
            Object u = request == null ? null : request.getAttribute("l3.user");
            a.put("operatorId", u == null ? null : String.valueOf(u));
            Object un = request == null ? null : request.getAttribute("l3.userName");
            a.put("operatorName", un == null ? null : String.valueOf(un));
            a.put("reason", isBlank(reason) ? null : reason);
            a.put("operTime", new Date());
            query.insertEventAudit(a);
        } catch (Exception ignore) {

        }
    }

    private static String uuid16() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String okJson() {
        return "{\"result\":\"success\"}";
    }

    private static String okJson(String message) {
        return "{\"result\":\"success\",\"message\":\"" + message + "\"}";
    }

    private static String failJson(String message) {
        return "{\"result\":\"fail\",\"message\":\"" + message + "\"}";
    }
}
