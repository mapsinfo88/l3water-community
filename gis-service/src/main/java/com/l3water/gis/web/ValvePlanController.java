package com.l3water.gis.web;

import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.gis.layer.ValvePlanService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class ValvePlanController {

    private final ValvePlanService service;

    public ValvePlanController(ValvePlanService service) {
        this.service = service;
    }

    @GetMapping(value = "/gis/analysis/plans", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> list() {
        return CodeEnvelope.success(service.list()).toMap();
    }

    @PostMapping(value = "/gis/analysis/plans", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> save(
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request) {
        try {
            return CodeEnvelope.success(service.save(body, actor(request))).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @GetMapping(value = "/gis/analysis/plans/{name}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> read(@PathVariable String name) {
        try {
            return CodeEnvelope.success(service.read(name)).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    @DeleteMapping(value = "/gis/analysis/plans/{name}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> remove(@PathVariable String name) {
        try {
            return CodeEnvelope.success(service.delete(name)).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }

    private static String actor(HttpServletRequest request) {
        Object name = request.getAttribute("l3.userName");
        if (name != null && !String.valueOf(name).isBlank()) {
            return String.valueOf(name);
        }
        Object sub = request.getAttribute("l3.user");
        return sub == null ? null : String.valueOf(sub);
    }
}
