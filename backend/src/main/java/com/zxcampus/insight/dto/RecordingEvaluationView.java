package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.RecordingEvaluation;
import java.time.LocalDateTime;
import java.util.List;

public record RecordingEvaluationView(
        Long id,
        String recordingId,
        String sessionRef,
        String teachingRequirement,
        String status,
        String transcriptText,
        String transcriptVersion,
        String transcriptError,
        Boolean transcriptSimulated,
        String evaluationOutput,
        String evaluationVersion,
        String evaluationError,
        boolean simulated,
        String createdBy,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<RecordingEvaluationAttemptView> evaluationAttempts) {

    public static RecordingEvaluationView from(RecordingEvaluation evaluation, List<RecordingEvaluationAttemptView> attempts) {
        return new RecordingEvaluationView(
                evaluation.id(), evaluation.recordingId(), evaluation.sessionRef(), evaluation.teachingRequirement(),
                evaluation.status().name(), evaluation.transcriptText(), evaluation.transcriptVersion(),
                evaluation.transcriptError(), evaluation.transcriptSimulated(),
                evaluation.evaluationOutput(), evaluation.evaluationVersion(),
                evaluation.evaluationError(), evaluation.simulated(), evaluation.createdBy(),
                evaluation.createdAt(), evaluation.updatedAt(), attempts);
    }
}
