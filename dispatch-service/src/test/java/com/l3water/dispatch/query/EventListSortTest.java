package com.l3water.dispatch.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

class EventListSortTest {

    private static String orderOf(Integer isReg) {
        return JdbcDispatchQuery.eventListOrderBy(isReg);
    }

    @Test
    void pendingAndRejectedSortByReportTime() {

        assertTrue(orderOf(0).startsWith(" order by Create_Time desc"), orderOf(0));
        assertTrue(orderOf(-1).startsWith(" order by Create_Time desc"), orderOf(-1));
    }

    @Test
    void dispatchedSortsByDispatchTime() {
        assertTrue(orderOf(2).startsWith(" order by Send_time desc"), orderOf(2));
    }

    @Test
    void filedAndAcceptedSortByRegTime() {
        assertTrue(orderOf(1).startsWith(" order by Reg_Time desc"), orderOf(1));

        assertTrue(orderOf(null).startsWith(" order by Reg_Time desc"), orderOf(null));
    }

    @Test
    void everyViewHasStableTieBreaker() {

        for (Integer isReg : new Integer[] {0, -1, 1, 2, null}) {
            String sql = orderOf(isReg);
            assertTrue(sql.contains(", Event_ID desc limit ? offset ?"), sql);
        }
    }

    @Test
    void selectEventListCarriesSortColumnAndUsesViewOrder() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), any(Object[].class)))
                .thenReturn(Collections.emptyList());
        JdbcDispatchQuery query = new JdbcDispatchQuery(jdbc);

        List<?> rows = query.selectEventList(null, 2, null, 0, 20);
        assertTrue(rows.isEmpty());

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), any(Object[].class));

        assertTrue(sql.getValue().contains("Send_time sendTime"), sql.getValue());
        assertTrue(sql.getValue().contains("order by Send_time desc, Event_ID desc"), sql.getValue());
        assertEquals(1, sql.getValue().split("order by", -1).length - 1);
    }
}
