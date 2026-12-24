package com.zxcampus.insight.dto;

import java.time.OffsetDateTime;

public record StudentRowView(
        String studentId,
        String studentNo,
        String studentName,
        StudentStatus status,
        Integer latestVersionNo,
        int submissionCount,
        OffsetDateTime firstSubmittedAt,
        OffsetDateTime lastSubmittedAt,
        OffsetDateTime firstReviewDecidedAt
) {
}
