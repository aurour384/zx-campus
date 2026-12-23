package com.zxcampus.insight.port;

import java.time.LocalDateTime;

public record RecordingEvaluation(
        Long id,
        String recordingId,
        String sessionRef,
        String teachingRequirement,
        RecordingEvaluationStatus status,
        String transcriptText,
        String transcriptVersion,
        String transcriptError,
        String evaluationOutput,
        String evaluationVersion,
        String evaluationError,
        boolean simulated,
        String createdBy,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static RecordingEvaluation starting(
            String recordingId, String sessionRef, String teachingRequirement, String createdBy, LocalDateTime now) {
        return new RecordingEvaluation(null, recordingId, sessionRef, teachingRequirement,
                RecordingEvaluationStatus.TRANSCRIBING, null, null, null, null, null, null,
                false, createdBy, now, now);
    }

    public RecordingEvaluation withTranscriptSuccess(
            String text, String version, boolean newSimulated, LocalDateTime now) {
        return new RecordingEvaluation(id, recordingId, sessionRef, teachingRequirement,
                RecordingEvaluationStatus.TRANSCRIBE_SUCCEEDED, text, version, null,
                evaluationOutput, evaluationVersion, evaluationError, newSimulated, createdBy, createdAt, now);
    }

    public RecordingEvaluation withTranscriptFailure(
            String error, String version, boolean newSimulated, LocalDateTime now) {
        return new RecordingEvaluation(id, recordingId, sessionRef, teachingRequirement,
                RecordingEvaluationStatus.TRANSCRIBE_FAILED, transcriptText, version, error,
                evaluationOutput, evaluationVersion, evaluationError, newSimulated, createdBy, createdAt, now);
    }

    public RecordingEvaluation withEvaluationSuccess(
            String output, String version, boolean newSimulated, LocalDateTime now) {
        return new RecordingEvaluation(id, recordingId, sessionRef, teachingRequirement,
                RecordingEvaluationStatus.EVALUATED, transcriptText, transcriptVersion, transcriptError,
                output, version, null, newSimulated, createdBy, createdAt, now);
    }

    public RecordingEvaluation withEvaluationFailure(
            String error, String version, boolean newSimulated, LocalDateTime now) {
        return new RecordingEvaluation(id, recordingId, sessionRef, teachingRequirement,
                RecordingEvaluationStatus.EVAL_FAILED, transcriptText, transcriptVersion, transcriptError,
                evaluationOutput, version, error, newSimulated, createdBy, createdAt, now);
    }
}
