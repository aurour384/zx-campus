package com.zxcampus.insight.port;

import java.time.LocalDateTime;

/** MySQL 任务表中的一条 AI 异步任务。 */
public record AiTask(
        Long id,
        AiTaskType taskType,
        String bizRef,
        int taskNo,
        AiTaskStatus status,
        String params,
        String errorCode,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime startedAt,
        LocalDateTime timeoutAt,
        LocalDateTime finishedAt) {

    public static AiTask queued(AiTaskType taskType, String bizRef, int taskNo, String params, LocalDateTime now) {
        return new AiTask(null, taskType, bizRef, taskNo, AiTaskStatus.QUEUED, params,
                null, null, now, null, null, null);
    }
}
