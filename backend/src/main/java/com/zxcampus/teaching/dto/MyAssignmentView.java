package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 学生待交列表：只含 PUBLISHED / CLOSED 的批次与本人提交状态。
 * 被退回时带出退回意见与需补齐材料，并标明可否补交。
 */
public record MyAssignmentView(
        String batchId,
        String batchNo,
        String title,
        String taskDescription,
        String scopeType,
        OffsetDateTime dueAt,
        OffsetDateTime publishedAt,
        String mySubmissionId,
        String mySubmissionStatus,
        Integer myVersionNo,
        String reviewDecision,
        String reviewComment,
        String reviewRequiredFix,
        OffsetDateTime reviewedAt,
        boolean canResubmit,
        List<Item> items) {

    public record Item(
            String batchItemId,
            String itemCode,
            String itemName,
            String itemType,
            boolean required,
            String remark) {
    }
}
