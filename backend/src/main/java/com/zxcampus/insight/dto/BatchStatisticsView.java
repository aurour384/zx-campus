package com.zxcampus.insight.dto;

import java.time.OffsetDateTime;

/**
 * 批次统计口径（需求 3.15 / 设计规范第 18 页）：
 * 提交率 = 至少提交过一次的人数 / 接收人数；
 * 通过率 = 已通过人数 / 接收人数；
 * 补交只增加提交次数，不增加提交人数。
 */
public record BatchStatisticsView(
        String batchId,
        String batchName,
        String className,
        String courseName,
        OffsetDateTime deadline,
        boolean simulated,
        String dataSource,
        int receivedCount,
        int submissionCount,
        int submittedCount,
        int resubmissionCount,
        int passedCount,
        int pendingSubmitCount,
        int pendingReviewCount,
        int returnedCount,
        RateView submitRate,
        RateView passRate,
        FirstReviewView firstReview
) {
}
