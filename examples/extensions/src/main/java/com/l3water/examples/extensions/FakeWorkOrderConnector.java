package com.l3water.examples.extensions;

import com.l3water.connector.WorkListQuery;
import com.l3water.connector.WorkOrderConnector;
import java.util.List;
import java.util.Map;

public final class FakeWorkOrderConnector implements WorkOrderConnector {
    private static final Map<String, Object> ROW = Map.of(
            "Example_ID", "example-1",
            "Task_State", "1",
            "Description", "Synthetic work order");

    @Override
    public List<Map<String, Object>> list(String domain, WorkListQuery query) {
        return "example".equals(domain) ? List.of(ROW) : List.of();
    }

    @Override
    public long count(String domain, WorkListQuery query) {
        return list(domain, query).size();
    }

    @Override
    public Map<String, Object> detail(String domain, String id) {
        return "example".equals(domain) && "example-1".equals(id) ? ROW : null;
    }
}
