package com.l3water.connector;

public record DataSourceDescriptor(String name, String kind) {

    public DataSourceDescriptor {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("数据源名不能为空");
        }
        kind = (kind == null || kind.isBlank()) ? "unknown" : kind;
    }
}
