package com.l3water.connector.mapping;

import java.time.Instant;

public record MappingRelease(
        String mappingId,
        int version,
        String sha256,
        String releaseId,
        String action,
        Instant publishedAt,
        String publishedBy) {
}
