package com.zxcampus.insight.port;

import java.time.OffsetDateTime;

public record BatchSummary(
        String batchId,
        String batchName,
        String className,
        String courseName,
        OffsetDateTime deadline,
        boolean simulated
) {
}
