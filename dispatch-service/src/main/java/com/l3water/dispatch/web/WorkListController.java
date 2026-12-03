package com.l3water.dispatch.web;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.dispatch.work.WorkDomain;
import com.l3water.dispatch.workquery.WorkQueryPort;
import com.l3water.dispatch.workquery.WorkQueryPort.Filters;
import com.l3water.dispatch.workquery.WorkQueryPort.Page;

@RestController
public class WorkListController {

    private final int maxPageSize;
    private static final int DEFAULT_PAGE_SIZE = 20;

    private final WorkQueryPort query;

    public WorkListController(WorkQueryPort query,
                              @Value("${dispatch.work.page-size-limit:200}") int maxPageSize) {
        this.query = query;
        this.maxPageSize = maxPageSize > 0 ? maxPageSize : 200;
    }

    @RequestMapping({"/workLeak/listPage", "/workLeak/listPage.do", "/workLeak/listPage.mvc"})
    public Map<String, Object> leakList(@RequestParam Map<String, String> p) {
        return listPage(WorkDomain.LEAK, p);
    }

    @RequestMapping({"/workLeak/detail", "/workLeak/detail.do", "/workLeak/detail.mvc"})
    public Map<String, Object> leakDetail(@RequestParam Map<String, String> p) {
        return detail(WorkDomain.LEAK, p);
    }

    @RequestMapping({"/workEquip/listPage", "/workEquip/listPage.do", "/workEquip/listPage.mvc"})
    public Map<String, Object> equipList(@RequestParam Map<String, String> p) {
        return listPage(WorkDomain.EQUIP, p);
    }

    @RequestMapping({"/workEquip/detail", "/workEquip/detail.do", "/workEquip/detail.mvc"})
    public Map<String, Object> equipDetail(@RequestParam Map<String, String> p) {
        return detail(WorkDomain.EQUIP, p);
    }

    @RequestMapping({"/workRepair/listPage", "/workRepair/listPage.do", "/workRepair/listPage.mvc"})
    public Map<String, Object> repairList(@RequestParam Map<String, String> p) {
        return listPage(WorkDomain.REPAIR, p);
    }

    @RequestMapping({"/workRepair/detail", "/workRepair/detail.do", "/workRepair/detail.mvc"})
    public Map<String, Object> repairDetail(@RequestParam Map<String, String> p) {
        return detail(WorkDomain.REPAIR, p);
    }

    @RequestMapping({"/workIllRunWater/listPage", "/workIllRunWater/listPage.do", "/workIllRunWater/listPage.mvc"})
    public Map<String, Object> illRunWaterList(@RequestParam Map<String, String> p) {
        return listPage(WorkDomain.ILL_RUN_WATER, p);
    }

    @RequestMapping({"/workIllRunWater/detail", "/workIllRunWater/detail.do", "/workIllRunWater/detail.mvc"})
    public Map<String, Object> illRunWaterDetail(@RequestParam Map<String, String> p) {
        return detail(WorkDomain.ILL_RUN_WATER, p);
    }

    @RequestMapping({"/workLocation/listPage", "/workLocation/listPage.do", "/workLocation/listPage.mvc"})
    public Map<String, Object> locationList(@RequestParam Map<String, String> p) {
        return listPage(WorkDomain.LOCATION, p);
    }

    @RequestMapping({"/workLocation/detail", "/workLocation/detail.do", "/workLocation/detail.mvc"})
    public Map<String, Object> locationDetail(@RequestParam Map<String, String> p) {
        return detail(WorkDomain.LOCATION, p);
    }

    @RequestMapping({"/workWaterSupply/listPage", "/workWaterSupply/listPage.do", "/workWaterSupply/listPage.mvc"})
    public Map<String, Object> waterSupplyList(@RequestParam Map<String, String> p) {
        return listPage(WorkDomain.WATER_SUPPLY, p);
    }

    @RequestMapping({"/workWaterSupply/detail", "/workWaterSupply/detail.do", "/workWaterSupply/detail.mvc"})
    public Map<String, Object> waterSupplyDetail(@RequestParam Map<String, String> p) {
        return detail(WorkDomain.WATER_SUPPLY, p);
    }

    private Map<String, Object> listPage(WorkDomain d, Map<String, String> p) {
        int pageNo = intOr(p.get("pageNo"), 1, 1, Integer.MAX_VALUE);
        int pageSize = intOr(p.get("pageSize"), DEFAULT_PAGE_SIZE, 1, maxPageSize);

        Set<String> statuses = null;
        if (p.get("taskStatus") != null && !p.get("taskStatus").isBlank()) {
            statuses = new TreeSet<>();
            for (String s : p.get("taskStatus").split(",")) {
                if (WorkQueryPort.VALID_STATUSES.contains(s.trim())) {
                    statuses.add(s.trim());
                }
            }
            if (statuses.isEmpty()) {
                statuses = null;
            }
        }

        Set<String> operators = null;
        String scope = p.get("operatorScope");
        if (scope != null && !scope.isBlank()) {
            operators = new TreeSet<>();
            for (String s : scope.split(",")) {
                String t = s.trim();
                if (!t.isEmpty()) {
                    operators.add(t);
                }
            }
            if (operators.isEmpty()) {
                operators = null;
            }
        }
        Filters f = new Filters(statuses, blankToNull(p.get("startTime")),
                blankToNull(p.get("endTime")), blankToNull(p.get("keyword")), operators);
        try {
            Page page = query.list(d, f, pageNo, pageSize);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("dataList", page.dataList());
            data.put("pageNo", page.pageNo());
            data.put("pageSize", page.pageSize());
            data.put("total", page.total());
            data.put("pages", page.pages());
            return CodeEnvelope.success(data).toMap();
        } catch (IllegalArgumentException e) {

            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    private Map<String, Object> detail(WorkDomain d, Map<String, String> p) {
        String id = firstNonNull(p.get("id"), p.get(d.pk), p.get(d.pk.toLowerCase()));
        Map<String, Object> row = id == null ? null : query.detail(d, id);

        return CodeEnvelope.success(row).toMap();
    }

    private static String firstNonNull(String... vs) {
        for (String v : vs) {
            if (v != null && !v.isEmpty()) {
                return v;
            }
        }
        return null;
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v;
    }

    private static int intOr(String v, int def, int min, int max) {
        if (v == null || v.isBlank()) {
            return def;
        }
        try {
            int n = Integer.parseInt(v.trim());
            return Math.max(min, Math.min(max, n));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
