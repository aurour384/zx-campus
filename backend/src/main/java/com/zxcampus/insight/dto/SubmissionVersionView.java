package com.zxcampus.insight.dto;

import java.time.OffsetDateTime;

public record SubmissionVersionView(
        int versionNo,
        OffsetDateTime submittedAt,
        ReviewView review
) {
}
