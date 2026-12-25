package com.zxcampus.insight.dto;

import java.util.List;

/** 调用记录详情；taskId 为最近一次异步任务编号（无异步任务时为 null）。 */
public record AiInvocationDetailView(
        AiInvocationView invocation,
        List<AiAttemptView> attempts,
        String taskId) {
}
