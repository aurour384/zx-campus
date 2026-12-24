package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.AiInvocationAttempt;
import java.time.LocalDateTime;

public record AiAttemptView(
        String id,
        int attemptNo,
        String status,
        boolean simulated,
        String output,
        String errorCode,
        String errorMessage,
        boolean lateResult,
        LocalDateTime startedAt,
        LocalDateTime finishedAt) {

    public static AiAttemptView from(AiInvocationAttempt attempt) {
        return new AiAttemptView(
                attempt.id() == null ? null : String.valueOf(attempt.id()),
                attempt.attemptNo(),
                attempt.status().name(),
                attempt.simulated(),
                attempt.output(),
                attempt.errorCode(),
                attempt.errorMessage(),
                attempt.lateResult(),
                attempt.startedAt(),
                attempt.finishedAt());
    }
}
