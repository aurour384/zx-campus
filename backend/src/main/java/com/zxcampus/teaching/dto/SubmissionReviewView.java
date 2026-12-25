package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;

/** 乙04：一条审核结论；改判时旧结论保留并标记被谁取代。 */
public record SubmissionReviewView(
        String reviewId,
        String submissionId,
        String studentId,
        int versionNo,
        String decision,
        String comment,
        String requiredFix,
        int roundNo,
        OffsetDateTime reviewedAt,
        String reviewerId,
        String reviewerName,
        String supersededByReviewId,
        OffsetDateTime supersededAt,
        String submissionStatus) {
}
