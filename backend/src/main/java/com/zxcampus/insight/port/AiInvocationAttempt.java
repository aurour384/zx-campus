package com.zxcampus.insight.port;

import java.time.LocalDateTime;

public record AiInvocationAttempt(
        Long id,
        Long invocationId,
        int attemptNo,
        AiAttemptStatus status,
        boolean simulated,
        String output,
        String errorCode,
        String errorMessage,
        boolean lateResult,
        LocalDateTime startedAt,
        LocalDateTime finishedAt,
        LocalDateTime createdAt) {
}
