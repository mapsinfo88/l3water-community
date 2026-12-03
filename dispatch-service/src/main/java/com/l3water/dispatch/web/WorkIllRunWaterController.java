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
public class WorkIllRunWaterController extends AbstractWorkController {

    private static final WorkDomain D = WorkDomain.ILL_RUN_WATER;

    public WorkIllRunWaterController(WorkTaskService tasks, WorkSupport support) {
        super(tasks, support);
    }

    @PostMapping({"/workIllRunWater/makeIllRunWaterTask", "/workIllRunWater/makeIllRunWaterTask.do", "/workIllRunWater/makeIllRunWaterTask.mvc"})
    public String makeIllRunWaterTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.make(D, support.form(D, p), p.get("eventId"),
                p.get("formtype"), p.get("parentFormId"), userId(req, p)));
    }

    @PostMapping({"/workIllRunWater/acceptIllRunWaterTask", "/workIllRunWater/acceptIllRunWaterTask.do", "/workIllRunWater/acceptIllRunWaterTask.mvc"})
    public String acceptIllRunWaterTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.accept(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workIllRunWater/refuseIllRunWaterTask", "/workIllRunWater/refuseIllRunWaterTask.do", "/workIllRunWater/refuseIllRunWaterTask.mvc"})
    public String refuseIllRunWaterTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.refuse(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workIllRunWater/submitIllRunWaterMobile", "/workIllRunWater/submitIllRunWaterMobile.do", "/workIllRunWater/submitIllRunWaterMobile.mvc"})
    public String submitIllRunWaterMobile(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.submitMobile(D, idOf(p), support.form(D, p),
                p.get("fileNames"), p.get("videoFileNames"), userId(req, p)));
    }

    @PostMapping({"/workIllRunWater/finishIllRunWaterMobile", "/workIllRunWater/finishIllRunWaterMobile.do", "/workIllRunWater/finishIllRunWaterMobile.mvc"})
    public String finishIllRunWaterMobile(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.finishMobile(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workIllRunWater/finishIllRunWaterTask", "/workIllRunWater/finishIllRunWaterTask.do", "/workIllRunWater/finishIllRunWaterTask.mvc"})
    public String finishIllRunWaterTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.finishTask(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    private static String idOf(Map<String, String> p) {
        String v = p.get("id");
        if (v != null && !v.isEmpty()) {
            return v;
        }

        for (String k : new String[] {"riunwateformId", "RiunWateForm_ID", "riunwateform_id", "taskId"}) {
            String x = p.get(k);
            if (x != null && !x.isEmpty()) {
                return x;
            }
        }
        return null;
    }
}
