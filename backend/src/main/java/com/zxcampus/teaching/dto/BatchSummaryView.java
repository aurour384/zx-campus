package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;

public record BatchSummaryView(
        String batchId,
        String batchNo,
        String classId,
        String title,
        String scopeType,
        String status,
        OffsetDateTime dueAt,
        OffsetDateTime publishedAt,
        int receiverCount,
        int pendingCount) {
}
