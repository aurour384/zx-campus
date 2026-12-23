package com.zxcampus.insight.dto;

/**
 * 首次批改耗时：从学生第一版提交算到第一次审核决定（通过或退回均算）。
 * 待审核记录不计入平均值，单独以 pendingReviewCount 列出。
 */
public record FirstReviewView(
        Integer averageMinutes,
        int reviewedStudentCount,
        int pendingReviewCount
) {
}
