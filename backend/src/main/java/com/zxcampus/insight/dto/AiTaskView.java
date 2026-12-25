package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.AiTask;
import java.time.LocalDateTime;

/** AI 异步任务视图：编号按字符串传输，避免 JavaScript 安全整数范围问题。 */
public record AiTaskView(
        String id,
        String taskType,
        String bizRef,
        int taskNo,
        String status,
        String errorCode,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime startedAt,
        LocalDateTime timeoutAt,
        LocalDateTime finishedAt) {

    public static AiTaskView from(AiTask task) {
        return new AiTaskView(
                String.valueOf(task.id()),
                task.taskType().name(),
                task.bizRef(),
                task.taskNo(),
                task.status().name(),
                task.errorCode(),
                task.errorMessage(),
                task.createdAt(),
                task.startedAt(),
                task.timeoutAt(),
                task.finishedAt());
    }
}
