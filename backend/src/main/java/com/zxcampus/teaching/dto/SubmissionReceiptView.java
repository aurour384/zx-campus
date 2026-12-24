package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;

public record SubmissionReceiptView(
        String submissionId,
        String batchId,
        int versionNo,
        String status,
        OffsetDateTime submittedAt,
        boolean snapshotSaved,
        String snapshotNote) {
}
