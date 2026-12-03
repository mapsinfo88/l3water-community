package com.l3water.bpmadapter.web;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.bpmadapter.engine.BpmDefinitionLoader;
import com.l3water.bpmadapter.engine.BpmnProcess;
import com.l3water.bpmadapter.engine.MiniProcessEngine;

@RestController
@RequestMapping("/bpm")
public class BpmController {

    private final MiniProcessEngine engine;
    private final BpmDefinitionLoader loader;

    public BpmController(MiniProcessEngine engine, BpmDefinitionLoader loader) {
        this.engine = engine;
        this.loader = loader;
    }

    @PostMapping("/process/start")
    public Object start(@RequestBody Map<String, Object> body) {
        try {
            String versionId = s(body.get("versionId"));
            String businessKey = s(body.get("businessKey"));
            String startUserId = s(body.get("startUserId"));
            return taskResult(engine.start(versionId, businessKey, startUserId, vars(body)));
        } catch (Exception e) {
            return fail(e);
        }
    }

    @PostMapping("/task/complete")
    public Object complete(@RequestBody Map<String, Object> body) {
        try {
            String taskId = s(body.get("taskId"));
            String userId = s(body.get("userId"));
            return taskResult(engine.complete(taskId, userId, vars(body)));
        } catch (Exception e) {
            return fail(e);
        }
    }

    private static Map<String, Object> taskResult(MiniProcessEngine.AdvanceResult ar) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("result", "success");
        r.put("processInstanceId", ar.processInstanceId);
        List<Map<String, Object>> list = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (MiniProcessEngine.TaskInfo t : ar.tasks) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("taskId", t.taskId);
            m.put("taskName", t.taskName);
            m.put("taskDefKey", t.taskDefKey);
            m.put("assignee", t.assignee);
            list.add(m);
            if (t.taskId != null) {
                ids.add(t.taskId);
            }
        }
        r.put("tasks", list);
        r.put("taskIds", ids);
        MiniProcessEngine.TaskInfo first = ar.tasks.isEmpty() ? null : ar.tasks.get(0);
        r.put("taskId", first == null ? null : first.taskId);
        r.put("taskName", first == null ? null : first.taskName);
        r.put("taskDefKey", first == null ? null : first.taskDefKey);
        r.put("ended", ar.ended);
        return r;
    }

    @PostMapping("/task/claim")
    public Object claim(@RequestBody Map<String, Object> body) {
        try {
            engine.claim(s(body.get("taskId")), s(body.get("userId")));
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("result", "success");
            return r;
        } catch (Exception e) {
            return fail(e);
        }
    }

    @PostMapping("/process/terminate")
    public Object terminate(@RequestBody Map<String, Object> body) {
        try {
            engine.terminate(s(body.get("processInstanceId")));
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("result", "success");
            return r;
        } catch (Exception e) {
            return fail(e);
        }
    }

    @GetMapping("/tasks")
    public Object tasks(@RequestParam(required = false) String assignee,
                        @RequestParam(required = false) String processInstanceId,
                        @RequestParam(required = false) String businessKey,
                        @RequestParam(required = false) String versionId) {
        try {
            List<Map<String, Object>> list = engine.runtimeTasks(assignee, processInstanceId,
                    businessKey, versionId);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("result", "success");
            r.put("tasks", list);
            r.put("total", list.size());
            return r;
        } catch (Exception e) {
            return fail(e);
        }
    }

    @GetMapping("/process/active")
    public Object processActive(@RequestParam String processInstanceId) {
        try {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("result", "success");
            r.put("active", engine.instanceActive(processInstanceId));
            return r;
        } catch (Exception e) {
            return fail(e);
        }
    }

    @GetMapping("/variables")
    public Object variables(@RequestParam String processInstanceId) {
        try {
            Map<String, Object> vars = engine.loadVariables(processInstanceId);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("result", "success");
            r.put("variables", vars);
            return r;
        } catch (Exception e) {
            return fail(e);
        }
    }

    @GetMapping("/definitions/{versionId}")
    public Object definition(@PathVariable String versionId) {
        try {
            BpmnProcess p = loader.byVersionId(versionId);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("result", "success");
            r.put("versionId", p.versionId);
            r.put("name", p.name);
            r.put("processKey", p.processKey);
            r.put("procDefId", p.procDefId);
            r.put("startId", p.startId());
            r.put("nodes", p.nodes());
            List<Map<String, Object>> flows = new java.util.ArrayList<>();
            for (String n : p.nodes().keySet()) {
                for (BpmnProcess.Flow f : p.outgoing(n)) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("from", n);
                    m.put("to", f.target);
                    m.put("condition", f.condition);
                    flows.add(m);
                }
            }
            r.put("flows", flows);
            return r;
        } catch (Exception e) {
            return fail(e);
        }
    }

    @PostMapping(value = "/task/exists", produces = "text/plain;charset=UTF-8")
    public String taskExists(@RequestParam("taskId") String taskId) {
        return engine.taskExists(taskId) ? "1" : "-1";
    }

    @PostMapping(value = "/task/existsBatch", produces = "text/plain;charset=UTF-8")
    public String taskExistsBatch(@RequestParam("taskIdsStr") String taskIdsStr) {
        if (taskIdsStr == null || taskIdsStr.isBlank()) {
            return "-1";
        }
        for (String id : taskIdsStr.split(",")) {
            if (!engine.taskExists(id.trim())) {
                return "-1";
            }
        }
        return "1";
    }

    @GetMapping("/ping")
    public ResponseEntity<Map<String, Object>> ping() {
        Map<String, Object> r = new HashMap<>();
        r.put("service", "bpm-adapter");
        r.put("engine", "l3-mini-bpmn");
        return ResponseEntity.ok(r);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> vars(Map<String, Object> body) {
        Object v = body.get("variables");
        return v instanceof Map ? (Map<String, Object>) v : new HashMap<>();
    }

    private static String s(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static Map<String, Object> fail(Exception e) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("result", "fail");
        r.put("message", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        return r;
    }
}
