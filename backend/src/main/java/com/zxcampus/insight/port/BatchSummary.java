package com.zxcampus.insight.port;

import java.time.OffsetDateTime;

public record BatchSummary(
        String batchId,
        String batchName,
        String classId,
        String className,
        String courseName,
        OffsetDateTime deadline,
        int receiverCount,
        boolean simulated
) {
}
