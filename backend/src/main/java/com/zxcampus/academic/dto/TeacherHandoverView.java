package com.zxcampus.academic.dto;

import java.util.List;

/** 甲01 / 甲02：交接清单与执行结果，明确区分「转移」与「保留原值」的历史证据。 */
public record TeacherHandoverView(
        String fromTeacherId,
        String fromTeacherName,
        String successorTeacherId,
        String successorTeacherName,
        String reason,
        List<String> transferredClassIds,
        List<String> transferredAssignmentIds,
        List<String> skippedAssignmentIds,
        List<String> transferredBatchIds,
        List<String> transferredPrepIds,
        long preservedSessionCount,
        long preservedReviewCount,
        long preservedConfirmedPrepCount) {
}
