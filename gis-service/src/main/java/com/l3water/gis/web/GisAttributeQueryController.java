package com.l3water.gis.web;

import java.util.Map;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.gis.layer.GisAttributeQueryService;
import com.l3water.gis.layer.GisAttributeQueryService.AttributeQuery;

@RestController
public class GisAttributeQueryController {

    private final GisAttributeQueryService service;

    public GisAttributeQueryController(GisAttributeQueryService service) {
        this.service = service;
    }

    @PostMapping({
        "/gis/query/byAttribute",
        "/gis/query/byAttribute.do",
        "/gis/query/byAttribute.mvc"
    })
    public Map<String, Object> byAttribute(@RequestBody(required = false) AttributeQuery body) {
        try {
            return CodeEnvelope.success(service.query(body)).toMap();
        } catch (IllegalArgumentException e) {
            return CodeEnvelope.failed(e.getMessage()).toMap();
        }
    }
}
