package com.l3water.gis.layer;

import java.util.List;
import java.util.Map;

public interface ValvePlanPort {

    record Summary(
            String name,
            String kind,
            String edgeId,
            String sourceNodeId,
            String createdAt,
            String createdBy) {}

    record Plan(
            String name,
            String kind,
            String edgeId,
            String sourceNodeId,
            String createdAt,
            String createdBy,
            Map<String, Object> features) {}

    List<Summary> list();

    Plan findByName(String name);

    boolean insert(Plan plan);

    boolean delete(String name);
}
