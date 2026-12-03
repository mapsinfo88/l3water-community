package com.l3water.gis.web;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.gis.layer.GisQueryPort;

@RestController
public class ValveController {

    private final GisQueryPort query;

    public ValveController(GisQueryPort query) {
        this.query = query;
    }

    @GetMapping(value = {"/gis/valves", "/gis/valves.do", "/gis/valves.mvc"},
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> valves(
            @RequestParam(required = false) String pno,
            @RequestParam(required = false) String material,
            @RequestParam(required = false) String spec,
            @RequestParam(defaultValue = "1") int pageNo,
            @RequestParam(defaultValue = "10") int pageSize) {

        int safePageNo = Math.max(pageNo, 1);
        int safePageSize = Math.min(Math.max(pageSize, 1), 200);
        GisQueryPort.ValvePage p = query.valves(pno, material, spec, safePageNo, safePageSize);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dataList", p.dataList());
        data.put("pageNo", p.pageNo());
        data.put("pageSize", p.pageSize());
        data.put("total", p.total());
        data.put("pages", p.pages());
        return CodeEnvelope.success(data).toMap();
    }

    @PostMapping(value = {"/gis/valves/{objectid}/state"},
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> updateValveState(
            @PathVariable long objectid,
            @RequestParam String onoff) {
        int n = query.updateValveOnOff(objectid, onoff);
        if (n <= 0) {
            return CodeEnvelope.failed("阀门不存在：" + objectid).toMap();
        }
        return CodeEnvelope.success(null).toMap();
    }
}
