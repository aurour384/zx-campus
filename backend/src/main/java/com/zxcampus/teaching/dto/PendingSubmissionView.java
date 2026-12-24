package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;

public record PendingSubmissionView(
        String submissionId,
        String studentId,
        String studentName,
        int versionNo,
        String status,
        OffsetDateTime submittedAt,
        boolean firstSubmission) {
}
