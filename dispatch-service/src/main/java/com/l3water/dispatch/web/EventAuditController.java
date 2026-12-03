package com.l3water.dispatch.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.dispatch.query.DispatchQueryPort;

@RestController
public class EventAuditController {

    private final DispatchQueryPort query;

    public EventAuditController(DispatchQueryPort query) {
        this.query = query;
    }

    @RequestMapping({"/event/audit", "/event/audit.do", "/event/audit.mvc"})
    public Map<String, Object> audit(@RequestParam(value = "eventId", required = false) String eventId) {
        List<Map<String, Object>> rows = (eventId == null || eventId.isBlank())
                ? List.of() : query.selectEventAudit(eventId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", rows);
        return CodeEnvelope.success(data).toMap();
    }
}
