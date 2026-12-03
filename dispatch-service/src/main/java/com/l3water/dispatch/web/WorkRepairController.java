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
public class WorkRepairController extends AbstractWorkController {

    private static final WorkDomain D = WorkDomain.REPAIR;

    public WorkRepairController(WorkTaskService tasks, WorkSupport support) {
        super(tasks, support);
    }

    @PostMapping({"/workRepair/makeRepairTask", "/workRepair/makeRepairTask.do", "/workRepair/makeRepairTask.mvc"})
    public String makeRepairTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.make(D, support.form(D, p), p.get("eventId"),
                p.get("formtype"), p.get("parentFormId"), userId(req, p)));
    }

    @PostMapping({"/workRepair/acceptRepairTask", "/workRepair/acceptRepairTask.do", "/workRepair/acceptRepairTask.mvc"})
    public String acceptRepairTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.accept(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workRepair/refuseRepairTask", "/workRepair/refuseRepairTask.do", "/workRepair/refuseRepairTask.mvc"})
    public String refuseRepairTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.refuse(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workRepair/submitRepairMobile", "/workRepair/submitRepairMobile.do", "/workRepair/submitRepairMobile.mvc"})
    public String submitRepairMobile(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.submitMobile(D, idOf(p), support.form(D, p),
                p.get("fileNames"), p.get("videoFileNames"), userId(req, p)));
    }

    @PostMapping({"/workRepair/finishRepairMobile", "/workRepair/finishRepairMobile.do", "/workRepair/finishRepairMobile.mvc"})
    public String finishRepairMobile(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.finishMobile(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workRepair/finishRepairTask", "/workRepair/finishRepairTask.do", "/workRepair/finishRepairTask.mvc"})
    public String finishRepairTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.finishTask(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    private static String idOf(Map<String, String> p) {
        String v = p.get("id");
        if (v != null && !v.isEmpty()) {
            return v;
        }

        for (String k : new String[] {"repairId", "Repair_ID", "repair_id", "taskId"}) {
            String x = p.get(k);
            if (x != null && !x.isEmpty()) {
                return x;
            }
        }
        return null;
    }
}
