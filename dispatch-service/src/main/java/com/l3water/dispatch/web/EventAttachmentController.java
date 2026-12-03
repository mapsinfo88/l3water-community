package com.l3water.dispatch.web;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.dispatch.query.DispatchQueryPort;

@RestController
public class EventAttachmentController {

    private final DispatchQueryPort query;

    public EventAttachmentController(DispatchQueryPort query) {
        this.query = query;
    }

    @RequestMapping({"/event/attachments", "/event/attachments.do", "/event/attachments.mvc"})
    public Map<String, Object> attachments(@RequestParam(value = "batchNum", required = false) String batchNum) {
        List<Map<String, Object>> rows = (batchNum == null || batchNum.isBlank())
                ? List.of() : query.selectAttachmentsByBatch(batchNum);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", rows);
        return CodeEnvelope.success(data).toMap();
    }

    @PostMapping({"/event/attachments/add", "/event/attachments/add.do", "/event/attachments/add.mvc"})
    public Map<String, Object> addAttachments(
            @RequestParam(value = "batchNum", required = false) String batchNum,
            @RequestParam(value = "fileNames", required = false) String fileNames,
            @RequestParam(value = "userId", required = false) String userId) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (isBlank(fileNames)) {
            r.put("result", "fail");
            r.put("message", "fileNames不能为空");
            return r;
        }
        try {
            Date now = new Date();
            String batch = isBlank(batchNum)
                    ? new SimpleDateFormat("yyyyMMddHHmmss").format(now) : batchNum;
            String path = new SimpleDateFormat("yyyy/MM/dd").format(now) + "/" + batch + "/";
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
                a.put("fromUser", isBlank(userId) ? null : userId);
                a.put("createTime", now);
                query.insertAttachment(a);
            }
            r.put("result", "success");
            r.put("batchNum", batch);
            return r;
        } catch (Exception e) {
            r.put("result", "fail");
            r.put("message", "操作异常");
            return r;
        }
    }

    @PostMapping({"/event/attachments/delete", "/event/attachments/delete.do", "/event/attachments/delete.mvc"})
    public Map<String, Object> deleteAttachment(
            @RequestParam(value = "id", required = false) String id) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (isBlank(id)) {
            r.put("result", "fail");
            r.put("message", "id不能为空");
            return r;
        }
        try {
            int n = query.deleteAttachmentById(id);
            if (n <= 0) {
                r.put("result", "fail");
                r.put("message", "附件不存在或已删除");
                return r;
            }
            r.put("result", "success");
            r.put("message", "删除成功");
            return r;
        } catch (Exception e) {
            r.put("result", "fail");
            r.put("message", "操作异常");
            return r;
        }
    }

    private static String uuid16() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
