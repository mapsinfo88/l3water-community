package com.l3water.mobile.report;

public enum ReportType {

    INSPECT("inspect", "稽查上报", "4", "稽查上报"),
    LEAK("leak", "测漏上报", "2", "测漏上报"),
    MAINTAIN("maintain", "养护上报", "4", "养护上报");

    private final String code;
    private final String label;
    private final String sourceId;
    private final String eventReason;

    ReportType(String code, String label, String sourceId, String eventReason) {
        this.code = code;
        this.label = label;
        this.sourceId = sourceId;
        this.eventReason = eventReason;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    public String sourceId() {
        return sourceId;
    }

    public String eventReason() {
        return eventReason;
    }

    public static ReportType of(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        for (ReportType t : values()) {
            if (t.code.equalsIgnoreCase(raw.trim())) {
                return t;
            }
        }
        return null;
    }
}
