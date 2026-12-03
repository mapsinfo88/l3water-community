package com.l3water.dispatch.web;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.dispatch.work.WorkDomain;
import com.l3water.dispatch.work.WorkSupport;
import com.l3water.dispatch.work.WorkTaskService;

@RestController
public class WorkWaterSupplyController extends AbstractWorkController {

    private static final WorkDomain D = WorkDomain.WATER_SUPPLY;

    public WorkWaterSupplyController(WorkTaskService tasks, WorkSupport support) {
        super(tasks, support);
    }

    @PostMapping({"/workWaterSupply/makeWaterSupplyTask", "/workWaterSupply/makeWaterSupplyTask.do", "/workWaterSupply/makeWaterSupplyTask.mvc"})
    public String makeWaterSupplyTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.make(D, support.form(D, p), p.get("eventId"),
                p.get("formtype"), p.get("parentFormId"), userId(req, p)));
    }

    @PostMapping({"/workWaterSupply/acceptWaterSupplyTask", "/workWaterSupply/acceptWaterSupplyTask.do", "/workWaterSupply/acceptWaterSupplyTask.mvc"})
    public String acceptWaterSupplyTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.accept(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workWaterSupply/refuseWaterSupplyTask", "/workWaterSupply/refuseWaterSupplyTask.do", "/workWaterSupply/refuseWaterSupplyTask.mvc"})
    public String refuseWaterSupplyTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.refuse(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workWaterSupply/submitWaterSupplyMobile", "/workWaterSupply/submitWaterSupplyMobile.do", "/workWaterSupply/submitWaterSupplyMobile.mvc"})
    public String submitWaterSupplyMobile(HttpServletRequest req, @RequestParam Map<String, String> p) {
        Map<String, Object> form = support.form(D, p);

        if (p.get("cutwaterReasonTotal") != null) {
            form.put("cutwaterReasonTotal", p.get("cutwaterReasonTotal"));
        }
        return support.of(tasks.submitMobile(D, idOf(p), form,
                p.get("fileNames"), p.get("videoFileNames"), userId(req, p)));
    }

    @PostMapping({"/workWaterSupply/finishWaterSupplyMobile", "/workWaterSupply/finishWaterSupplyMobile.do", "/workWaterSupply/finishWaterSupplyMobile.mvc"})
    public String finishWaterSupplyMobile(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.finishMobile(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workWaterSupply/finishWaterSupplyTask", "/workWaterSupply/finishWaterSupplyTask.do", "/workWaterSupply/finishWaterSupplyTask.mvc"})
    public String finishWaterSupplyTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.finishTask(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    private static String idOf(Map<String, String> p) {
        String v = p.get("id");
        if (v != null && !v.isEmpty()) {
            return v;
        }

        for (String k : new String[] {"cutwaterId", "CutWater_ID", "cutwater_id", "taskId"}) {
            String x = p.get(k);
            if (x != null && !x.isEmpty()) {
                return x;
            }
        }
        return null;
    }
}
