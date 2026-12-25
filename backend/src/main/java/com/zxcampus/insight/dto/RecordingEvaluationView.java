package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.RecordingEvaluation;
import java.time.LocalDateTime;
import java.util.List;

/** 录屏转写与评价视图；taskId 为最近一次异步任务编号（转写或评价任务）。 */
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
        List<RecordingEvaluationAttemptView> evaluationAttempts,
        String taskId) {

    public static RecordingEvaluationView from(RecordingEvaluation evaluation,
            List<RecordingEvaluationAttemptView> attempts, String taskId) {
        return new RecordingEvaluationView(
                evaluation.id(), evaluation.recordingId(), evaluation.sessionRef(), evaluation.teachingRequirement(),
                evaluation.status().name(), evaluation.transcriptText(), evaluation.transcriptVersion(),
                evaluation.transcriptError(), evaluation.transcriptSimulated(),
                evaluation.evaluationOutput(), evaluation.evaluationVersion(),
                evaluation.evaluationError(), evaluation.simulated(), evaluation.createdBy(),
                evaluation.createdAt(), evaluation.updatedAt(), attempts, taskId);
    }
}
