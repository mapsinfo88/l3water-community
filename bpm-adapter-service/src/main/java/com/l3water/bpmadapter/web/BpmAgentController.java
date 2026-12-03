package com.l3water.bpmadapter.web;

import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.bpmadapter.admin.BpmAgentAdminService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/bpm/design/agents")
public class BpmAgentController {

    private final BpmAgentAdminService admin;

    public BpmAgentController(BpmAgentAdminService admin) {
        this.admin = admin;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> list(HttpServletRequest request) {
        String userId = currentUser(request);
        if (userId == null) {
            return CodeEnvelope.failed("未登录或会话已失效").toMap();
        }
        return CodeEnvelope.success(admin.listRules(userId)).toMap();
    }

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> save(@RequestBody(required = false) Map<String, Object> body,
                                    HttpServletRequest request) {
        String userId = currentUser(request);
        if (userId == null) {
            return CodeEnvelope.failed("未登录或会话已失效").toMap();
        }
        try {
            return CodeEnvelope.success(admin.saveRule(body, userId)).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @PostMapping(value = "/{agentId}/delete", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> delete(@PathVariable String agentId, HttpServletRequest request) {
        String userId = currentUser(request);
        if (userId == null) {
            return CodeEnvelope.failed("未登录或会话已失效").toMap();
        }
        try {
            return CodeEnvelope.success(admin.deleteRule(agentId, userId)).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @PostMapping(value = "/{agentId}/toggle", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> toggle(@PathVariable String agentId,
                                      @RequestBody(required = false) Map<String, Object> body,
                                      HttpServletRequest request) {
        String userId = currentUser(request);
        if (userId == null) {
            return CodeEnvelope.failed("未登录或会话已失效").toMap();
        }
        try {
            return CodeEnvelope.success(
                    admin.toggleRule(agentId, body == null ? null : body.get("enabled"), userId)).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    private static String currentUser(HttpServletRequest request) {
        Object value = request == null ? null : request.getAttribute("l3.user");
        return value == null ? null : String.valueOf(value);
    }
}
