package com.l3water.connector;

import java.util.List;
import java.util.Map;

public interface WorkOrderConnector {

    List<Map<String, Object>> list(String domain, WorkListQuery query);

    long count(String domain, WorkListQuery query);

    Map<String, Object> detail(String domain, String id);
}
