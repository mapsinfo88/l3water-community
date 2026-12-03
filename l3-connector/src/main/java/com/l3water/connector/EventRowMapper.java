package com.l3water.connector;

import com.l3water.domain.event.Event;
import com.l3water.domain.event.EventRegState;
import com.l3water.domain.geo.GeoPoint;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;

final class EventRowMapper {

    private EventRowMapper() {
    }

    static Event map(ResultSet rs, Map<String, Integer> idx) throws SQLException {
        Integer isReg = intOrNull(rs, idx, "isReg");
        EventRegState state = EventRegState.of(isReg);

        return new Event(
                str(rs, idx, "eventId"),
                str(rs, idx, "sourceId"),
                str(rs, idx, "eventDes"),
                str(rs, idx, "eventAddr"),
                str(rs, idx, "eventLevel"),
                geo(rs, idx, "eventAddrX", "eventAddrY"),
                instant(rs, idx, "createTime"),
                instant(rs, idx, "regTime"),
                state,
                str(rs, idx, "reporter"),
                null,
                str(rs, idx, "userTelphone"),
                str(rs, idx, "batchNum"),
                str(rs, idx, "image"),
                str(rs, idx, "video"),
                str(rs, idx, "eventReason"),
                intOrNull(rs, idx, "limitTime"),
                instant(rs, idx, "sendTime"),
                null
        );
    }

    private static Integer at(Map<String, Integer> idx, String alias) {
        return idx.get(alias.toLowerCase(Locale.ROOT));
    }

    private static String str(ResultSet rs, Map<String, Integer> idx, String alias) throws SQLException {
        Integer i = at(idx, alias);
        return i == null ? null : rs.getString(i);
    }

    private static Integer intOrNull(ResultSet rs, Map<String, Integer> idx, String alias)
            throws SQLException {
        Integer i = at(idx, alias);
        if (i == null) {
            return null;
        }
        Object v = rs.getObject(i);
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return n.intValue();
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : Integer.valueOf(s);
    }

    private static Instant instant(ResultSet rs, Map<String, Integer> idx, String alias)
            throws SQLException {
        Integer i = at(idx, alias);
        if (i == null) {
            return null;
        }
        Timestamp ts = rs.getTimestamp(i);
        return ts == null ? null : ts.toInstant();
    }

    private static GeoPoint geo(ResultSet rs, Map<String, Integer> idx, String lonAlias, String latAlias)
            throws SQLException {
        Double lon = doubleOrNull(rs, idx, lonAlias);
        Double lat = doubleOrNull(rs, idx, latAlias);
        return GeoPoint.ofNullable(lon, lat);
    }

    private static Double doubleOrNull(ResultSet rs, Map<String, Integer> idx, String alias)
            throws SQLException {
        Integer i = at(idx, alias);
        if (i == null) {
            return null;
        }
        Object v = rs.getObject(i);
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : Double.valueOf(s);
    }
}
