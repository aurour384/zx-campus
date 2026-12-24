package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record SubmissionView(
        String submissionId,
        String batchId,
        String studentId,
        String studentName,
        String classId,
        int versionNo,
        String status,
        OffsetDateTime submittedAt,
        String summary,
        String repoUrl,
        String branchUrl,
        boolean snapshotSaved,
        String snapshotNote,
        List<Item> items,
        List<Version> versions) {

    public record Item(
            String batchItemId,
            String itemCode,
            String itemName,
            String itemType,
            String textContent,
            String fileId,
            String externalUrl,
            boolean missing) {
    }

    public record Version(
            String submissionId,
            int versionNo,
            String status,
            OffsetDateTime submittedAt) {
    }
}
