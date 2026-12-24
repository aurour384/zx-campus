package com.zxcampus.insight.port;

import java.time.OffsetDateTime;

public record ReviewRecord(
        ReviewResult result,
        OffsetDateTime decidedAt,
        String comment
) {
    public enum ReviewResult {
        PASSED,
        RETURNED
    }
}
