package com.zxcampus.platform.dto;

import java.time.OffsetDateTime;

public record ParameterHistoryView(
        String historyId,
        String parameterId,
        String key,
        int version,
        String value,
        String updatedBy,
        OffsetDateTime changedAt,
        String changeNote) {
}
