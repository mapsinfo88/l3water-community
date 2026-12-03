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
public class WorkEquipController extends AbstractWorkController {

    private static final WorkDomain D = WorkDomain.EQUIP;

    public WorkEquipController(WorkTaskService tasks, WorkSupport support) {
        super(tasks, support);
    }

    @PostMapping({"/workEquip/makeEquipTask", "/workEquip/makeEquipTask.do", "/workEquip/makeEquipTask.mvc"})
    public String makeEquipTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.make(D, support.form(D, p), p.get("eventId"),
                p.get("formtype"), p.get("parentFormId"), userId(req, p)));
    }

    @PostMapping({"/workEquip/acceptEquipTask", "/workEquip/acceptEquipTask.do", "/workEquip/acceptEquipTask.mvc"})
    public String acceptEquipTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.accept(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workEquip/refuseEquipTask", "/workEquip/refuseEquipTask.do", "/workEquip/refuseEquipTask.mvc"})
    public String refuseEquipTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.refuse(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workEquip/submitEquipMobile", "/workEquip/submitEquipMobile.do", "/workEquip/submitEquipMobile.mvc"})
    public String submitEquipMobile(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.submitMobile(D, idOf(p), support.form(D, p),
                p.get("fileNames"), p.get("videoFileNames"), userId(req, p)));
    }

    @PostMapping({"/workEquip/finishEquipMobile", "/workEquip/finishEquipMobile.do", "/workEquip/finishEquipMobile.mvc"})
    public String finishEquipMobile(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.finishMobile(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    @PostMapping({"/workEquip/finishEquipTask", "/workEquip/finishEquipTask.do", "/workEquip/finishEquipTask.mvc"})
    public String finishEquipTask(HttpServletRequest req, @RequestParam Map<String, String> p) {
        return support.of(tasks.finishTask(D, idOf(p), p.get("taskId"), userId(req, p)));
    }

    private static String idOf(Map<String, String> p) {
        String v = p.get("id");
        if (v != null && !v.isEmpty()) {
            return v;
        }

        for (String k : new String[] {"repairformId", "RepairForm_ID", "repairform_id", "taskId"}) {
            String x = p.get(k);
            if (x != null && !x.isEmpty()) {
                return x;
            }
        }
        return null;
    }
}
