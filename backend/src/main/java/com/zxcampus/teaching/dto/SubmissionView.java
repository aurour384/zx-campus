package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 乙05：一次查看即含「本版原件 + 该生该批全部版本 + 每版全部审核结论」，
 * 补交后旧版本原件与退回意见仍可回看。
 */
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
        boolean latestVersion,
        boolean resubmittable,
        List<Item> items,
        List<Version> versions,
        Review latestReview) {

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
            String previousSubmissionId,
            String status,
            OffsetDateTime submittedAt,
            List<Review> reviews) {
    }

    public record Review(
            String reviewId,
            String decision,
            String comment,
            String requiredFix,
            int roundNo,
            OffsetDateTime reviewedAt,
            String reviewerId,
            String reviewerName,
            String supersededByReviewId,
            OffsetDateTime supersededAt) {
    }
}
