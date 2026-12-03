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
public class WorkLocationController extends AbstractWorkController {

    private static final WorkDomain D = WorkDomain.LOCATION;

    public WorkLocationController(WorkTaskService tasks, WorkSupport support) {
        super(tasks, support);
    }

    @PostMapping({"/workLocation/makeLocationTask", "/workLocation/makeLocationTask.do", "/workLocation/makeLocationTask.mvc"})
    public String makeLocationTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.make(D, support.form(D, p), p.get("eventId"),
                p.get("formtype"), p.get("parentFormId"), userId(req, p)));
    }

    @PostMapping({"/workLocation/acceptLocationTask", "/workLocation/acceptLocationTask.do", "/workLocation/acceptLocationTask.mvc"})
    public String acceptLocationTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.accept(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workLocation/refuseLocationTask", "/workLocation/refuseLocationTask.do", "/workLocation/refuseLocationTask.mvc"})
    public String refuseLocationTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.refuse(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workLocation/submitLocationMobile", "/workLocation/submitLocationMobile.do", "/workLocation/submitLocationMobile.mvc"})
    public String submitLocationMobile(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.submitMobile(D, idOf(p), support.form(D, p),
                p.get("fileNames"), p.get("videoFileNames"), userId(req, p)));
    }

    @PostMapping({"/workLocation/finishLocationMobile", "/workLocation/finishLocationMobile.do", "/workLocation/finishLocationMobile.mvc"})
    public String finishLocationMobile(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.finishMobile(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workLocation/finishLocationTask", "/workLocation/finishLocationTask.do", "/workLocation/finishLocationTask.mvc"})
    public String finishLocationTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.finishTask(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    private static String idOf(Map<String, String> p) {
        String v = p.get("id");
        if (v != null && !v.isEmpty()) {
            return v;
        }

        for (String k : new String[] {"locationId", "Location_ID", "location_id", "taskId"}) {
            String x = p.get(k);
            if (x != null && !x.isEmpty()) {
                return x;
            }
        }
        return null;
    }
}
