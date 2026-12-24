package com.zxcampus.insight.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record StudentDetailView(
        String studentId,
        String studentNo,
        String studentName,
        StudentStatus status,
        int submissionCount,
        OffsetDateTime firstSubmittedAt,
        OffsetDateTime firstReviewDecidedAt,
        List<SubmissionVersionView> versions
) {
}
