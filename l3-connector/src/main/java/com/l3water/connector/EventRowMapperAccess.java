package com.l3water.connector;

import com.l3water.domain.event.Event;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

public final class EventRowMapperAccess {

    private EventRowMapperAccess() {
    }

    public static Event map(ResultSet rs, Map<String, Integer> idx) throws SQLException {
        return EventRowMapper.map(rs, idx);
    }
}
