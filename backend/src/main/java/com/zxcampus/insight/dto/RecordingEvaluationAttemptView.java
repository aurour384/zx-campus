package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.RecordingEvaluationAttempt;
import java.time.LocalDateTime;

public record RecordingEvaluationAttemptView(
        Long id,
        int attemptNo,
        String status,
        boolean simulated,
        String output,
        String errorMessage,
        LocalDateTime createdAt) {

    public static RecordingEvaluationAttemptView from(RecordingEvaluationAttempt attempt) {
        return new RecordingEvaluationAttemptView(
                attempt.id(), attempt.attemptNo(), attempt.status().name(), attempt.simulated(),
                attempt.output(), attempt.errorMessage(), attempt.createdAt());
    }
}
