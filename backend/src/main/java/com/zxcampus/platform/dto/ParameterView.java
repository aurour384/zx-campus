package com.zxcampus.platform.dto;

import java.time.OffsetDateTime;

public record ParameterView(
        String parameterId,
        String key,
        String value,
        String valueType,
        String description,
        String status,
        int version,
        String updatedBy,
        OffsetDateTime updatedAt) {
}
