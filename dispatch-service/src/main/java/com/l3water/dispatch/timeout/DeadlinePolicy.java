package com.l3water.dispatch.timeout;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.l3water.dispatch.work.WorkDomain;

@Component
public class DeadlinePolicy {

    private enum Unit { DAYS, HOURS, DATETIME }

    private record Rule(String column, Unit unit) {}

    private static final Map<WorkDomain, Rule> RULES = Map.of(
            WorkDomain.LEAK, new Rule("leak_limit_time", Unit.DAYS),
            WorkDomain.REPAIR, new Rule("repair_limittime", Unit.DAYS),
            WorkDomain.EQUIP, new Rule("repaired_limit", Unit.HOURS),
            WorkDomain.LOCATION, new Rule("limit_hour", Unit.HOURS),
            WorkDomain.ILL_RUN_WATER, new Rule("limittime", Unit.HOURS),
            WorkDomain.WATER_SUPPLY, new Rule("plan_end_time", Unit.DATETIME));

    public Date compute(WorkDomain d, Map<String, Object> form, Date sendTime) {
        Date base = sendTime == null ? new Date() : sendTime;

        Object explicit = get(form, "deadline");
        Date explicitDate = toDate(explicit);
        if (explicitDate != null) {
            return explicitDate;
        }

        Double hours = toDouble(get(form, "limit_hours"));
        if (hours != null && hours > 0) {
            return plusHours(base, hours);
        }

        Rule rule = RULES.get(d);
        if (rule == null) {
            return null;
        }
        Object raw = get(form, rule.column());
        if (rule.unit() == Unit.DATETIME) {
            return toDate(raw);
        }
        Double v = toDouble(raw);
        if (v == null || v <= 0) {
            return null;
        }
        return rule.unit() == Unit.DAYS ? plusHours(base, v * 24) : plusHours(base, v);
    }

    private static Object get(Map<String, Object> form, String key) {
        if (form == null) {
            return null;
        }
        Object direct = form.get(key);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, Object> e : form.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(key)) {
                return e.getValue();
            }
        }
        return null;
    }

    private static Date plusHours(Date base, double hours) {
        long millis = Math.round(hours * 3600_000d);
        return new Date(base.getTime() + millis);
    }

    private static Double toDouble(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        String s = String.valueOf(v).trim();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Date toDate(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof Date d) {
            return d;
        }
        if (v instanceof LocalDateTime ldt) {
            return Date.from(ldt.atZone(ZoneId.systemDefault()).toInstant());
        }
        String s = String.valueOf(v).trim();
        if (s.length() < 10) {
            return null;
        }
        String normalized = s.replace('T', ' ');
        if (normalized.length() == 10) {
            normalized = normalized + " 00:00:00";
        }
        if (normalized.length() > 19) {
            normalized = normalized.substring(0, 19);
        }
        try {
            LocalDateTime ldt = LocalDateTime.parse(normalized.replace(' ', 'T'));
            return Date.from(ldt.atZone(ZoneId.systemDefault()).toInstant());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
