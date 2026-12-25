package com.zxcampus.insight.dto;

/** A16「改进」栏计数：open = 未办结总数；pendingEvidence = 待老师提交落实说明；pendingClose = 已提交待管理者办结。 */
public record ImprovementCountsView(
        int open,
        int pendingEvidence,
        int pendingClose
) {
}
