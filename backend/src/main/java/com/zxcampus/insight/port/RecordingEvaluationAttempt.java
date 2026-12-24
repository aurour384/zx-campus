package com.zxcampus.insight.port;

import java.time.LocalDateTime;

public record RecordingEvaluationAttempt(
        Long id,
        Long evaluationId,
        int attemptNo,
        AiAttemptStatus status,
        boolean simulated,
        String output,
        String errorMessage,
        LocalDateTime createdAt) {
}
