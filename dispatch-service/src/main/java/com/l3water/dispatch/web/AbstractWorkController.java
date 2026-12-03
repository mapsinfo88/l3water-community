package com.l3water.dispatch.web;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import com.l3water.dispatch.work.WorkSupport;
import com.l3water.dispatch.work.WorkTaskService;

public abstract class AbstractWorkController {

    protected final WorkTaskService tasks;
    protected final WorkSupport support;

    protected AbstractWorkController(WorkTaskService tasks, WorkSupport support) {
        this.tasks = tasks;
        this.support = support;
    }

    protected String userId(HttpServletRequest req, Map<String, String> p) {
        Object u = req.getAttribute("l3.user");
        if (u != null) {
            return String.valueOf(u);
        }
        String fromParam = p.get("userId");
        return fromParam == null ? "" : fromParam;
    }

}
