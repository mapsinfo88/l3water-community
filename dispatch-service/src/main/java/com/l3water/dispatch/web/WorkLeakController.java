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
public class WorkLeakController extends AbstractWorkController {

    private static final WorkDomain D = WorkDomain.LEAK;

    public WorkLeakController(WorkTaskService tasks, WorkSupport support) {
        super(tasks, support);
    }

    @PostMapping({"/workLeak/makeLeakTask", "/workLeak/makeLeakTask.do", "/workLeak/makeLeakTask.mvc"})
    public String makeLeakTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.make(D, support.form(D, p), p.get("eventId"),
                p.get("formtype"), p.get("parentFormId"), userId(req, p)));
    }

    @PostMapping({"/workLeak/acceptLeakTask", "/workLeak/acceptLeakTask.do", "/workLeak/acceptLeakTask.mvc"})
    public String acceptLeakTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.accept(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workLeak/refuseLeakTask", "/workLeak/refuseLeakTask.do", "/workLeak/refuseLeakTask.mvc"})
    public String refuseLeakTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.refuse(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workLeak/submitLeakMobile", "/workLeak/submitLeakMobile.do", "/workLeak/submitLeakMobile.mvc"})
    public String submitLeakMobile(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.submitMobile(D, idOf(p), support.form(D, p),
                p.get("fileNames"), p.get("videoFileNames"), userId(req, p)));
    }

    @PostMapping({"/workLeak/finishLeakMobile", "/workLeak/finishLeakMobile.do", "/workLeak/finishLeakMobile.mvc"})
    public String finishLeakMobile(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.finishMobile(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workLeak/finishLeakTask", "/workLeak/finishLeakTask.do", "/workLeak/finishLeakTask.mvc"})
    public String finishLeakTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.finishTask(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    private static String idOf(Map<String, String> p) {
        String v = p.get("id");
        if (v != null && !v.isEmpty()) {
            return v;
        }

        for (String k : new String[] {"leakId", "Leak_ID", "leak_id", "taskId"}) {
            String x = p.get(k);
            if (x != null && !x.isEmpty()) {
                return x;
            }
        }
        return null;
    }
}
