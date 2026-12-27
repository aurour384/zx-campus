package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 乙05：成长履历聚合。老师确认的课程进度与每份已提交作品并列展示；
 * 草稿不入履历，每版提交保留原件、审核结论与补交链。
 */
public record GrowthResumeView(
        String studentId,
        String studentName,
        String classId,
        List<Progress> progress,
        List<Work> works) {

    public record Progress(
            String courseVersionId,
            String courseVersionName,
            boolean learned,
            OffsetDateTime learnedAt,
            String confirmedBy,
            String confirmedByName,
            OffsetDateTime updatedAt) {
    }

    public record Work(
            String submissionId,
            String batchId,
            String batchNo,
            String batchTitle,
            String classId,
            String courseVersionId,
            String sessionId,
            String teacherId,
            String teacherName,
            int versionNo,
            String status,
            OffsetDateTime submittedAt,
            String summary,
            String repoUrl,
            String branchUrl,
            boolean snapshotSaved,
            String snapshotNote,
            List<Item> items,
            List<Review> reviews) {
    }

    public record Item(
            String itemCode,
            String itemName,
            String itemType,
            String textContent,
            String fileId,
            String externalUrl,
            boolean missing) {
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
            boolean superseded) {
    }
}
