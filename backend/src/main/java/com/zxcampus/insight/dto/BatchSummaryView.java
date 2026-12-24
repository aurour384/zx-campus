package com.zxcampus.insight.dto;

import java.time.OffsetDateTime;

public record BatchSummaryView(
        String batchId,
        String batchName,
        String className,
        String courseName,
        OffsetDateTime deadline,
        int receivedCount,
        boolean simulated,
        String dataSource
) {
}
