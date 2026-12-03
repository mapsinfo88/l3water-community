package com.l3water.examples.extensions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.l3water.connector.WorkListQuery;
import org.junit.jupiter.api.Test;

class FakeWorkOrderConnectorTest {
    private final FakeWorkOrderConnector connector = new FakeWorkOrderConnector();
    private final WorkListQuery query = WorkListQuery.of(null, null, null, null, null, 1, 20);

    @Test
    void listAndCountUseSyntheticRows() {
        var rows = connector.list("example", query);

        assertEquals(1, rows.size());
        assertEquals("example-1", rows.get(0).get("Example_ID"));
        assertEquals(1, connector.count("example", query));
    }

    @Test
    void detailAndUnknownDomainHaveExplicitEmptyStates() {
        assertEquals("Synthetic work order", connector.detail("example", "example-1").get("Description"));
        assertNull(connector.detail("example", "missing"));
        assertEquals(0, connector.count("missing", query));
    }
}
