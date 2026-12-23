package com.zxcampus.insight.port;

import java.time.OffsetDateTime;
import java.util.List;

public record BatchRecord(
        String batchId,
        String batchName,
        String className,
        String courseName,
        OffsetDateTime deadline,
        boolean simulated,
        List<ReceiverRecord> receivers
) {
    public BatchRecord {
        receivers = receivers == null ? List.of() : List.copyOf(receivers);
    }
}
