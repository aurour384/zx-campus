package com.zxcampus.insight.port;

import java.time.OffsetDateTime;

public record SubmissionRecord(
        int versionNo,
        OffsetDateTime submittedAt,
        ReviewRecord review
) {
}
