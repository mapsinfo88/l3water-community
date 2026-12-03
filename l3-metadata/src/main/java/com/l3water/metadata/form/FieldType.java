package com.l3water.metadata.form;

public enum FieldType {

    TEXT("text"),

    NUMBER("number"),

    SELECT("select"),

    MULTI_SELECT("multiselect"),

    DATETIME("datetime"),

    DATE("date"),

    SWITCH("switch"),

    PHOTO("photo"),

    VIDEO("video"),

    LOCATION("location");

    private final String wireName;

    FieldType(String wireName) {
        this.wireName = wireName;
    }

    public String wireName() {
        return wireName;
    }

    public static FieldType from(String wireName) {
        for (FieldType t : values()) {
            if (t.wireName.equals(wireName)) {
                return t;
            }
        }
        throw new IllegalArgumentException("未知字段类型：" + wireName);
    }
}
