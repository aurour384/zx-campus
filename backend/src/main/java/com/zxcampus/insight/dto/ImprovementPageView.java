package com.zxcampus.insight.dto;

import java.util.List;

/** A16「改进」栏：统计（counts，与当前筛选一致）、筛选可选项与下钻名单分页。 */
public record ImprovementPageView(
        int total,
        int page,
        int pageSize,
        ImprovementCountsView counts,
        ImprovementFilterOptionsView options,
        List<ImprovementTaskView> items
) {
}
