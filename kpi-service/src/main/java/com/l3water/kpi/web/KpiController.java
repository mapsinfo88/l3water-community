package com.l3water.kpi.web;

import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.l3water.kpi.service.KpiService;

@RestController
public class KpiController {

    private final KpiService svc;

    public KpiController(KpiService svc) {
        this.svc = svc;
    }

    @GetMapping("/kpi/repairTimely")
    public List<Map<String, Object>> repairTimely(@RequestParam String monthStart,
            @RequestParam(required = false) String monthEnd) {
        return svc.report("repairTimely", monthStart, monthEnd);
    }

    @GetMapping("/kpi/leakTimely")
    public List<Map<String, Object>> leakTimely(@RequestParam String monthStart,
            @RequestParam(required = false) String monthEnd) {
        return svc.report("leakTimely", monthStart, monthEnd);
    }

    @GetMapping("/kpi/valveTimely")
    public List<Map<String, Object>> valveTimely(@RequestParam String monthStart,
            @RequestParam(required = false) String monthEnd) {
        return svc.report("valveTimely", monthStart, monthEnd);
    }

    @GetMapping("/kpi/inspectionAbnormal")
    public List<Map<String, Object>> inspectionAbnormal(@RequestParam String monthStart,
            @RequestParam(required = false) String monthEnd) {
        return svc.report("inspectionAbnormal", monthStart, monthEnd);
    }

    @GetMapping("/kpi/inspectionFinish")
    public List<Map<String, Object>> inspectionFinish(@RequestParam String monthStart,
            @RequestParam(required = false) String monthEnd) {
        return svc.report("inspectionFinish", monthStart, monthEnd);
    }

    @GetMapping("/kpi/dispatchEvent")
    public List<Map<String, Object>> dispatchEvent(@RequestParam String monthStart,
            @RequestParam(required = false) String monthEnd) {
        return svc.report("dispatchEvent", monthStart, monthEnd);
    }

    @GetMapping("/kpi/dispatchReback")
    public List<Map<String, Object>> dispatchReback(@RequestParam String monthStart,
            @RequestParam(required = false) String monthEnd) {
        return svc.report("dispatchReback", monthStart, monthEnd);
    }
}
