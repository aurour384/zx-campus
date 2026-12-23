package com.zxcampus.insight.port;

import java.util.List;
import java.util.Optional;

public interface RecordingEvaluationRepository {

    RecordingEvaluation save(RecordingEvaluation evaluation);

    RecordingEvaluation update(RecordingEvaluation evaluation);

    Optional<RecordingEvaluation> findById(long id);

    List<RecordingEvaluation> findAll(String recordingId);

    RecordingEvaluationAttempt saveAttempt(RecordingEvaluationAttempt attempt);

    List<RecordingEvaluationAttempt> findAttempts(long evaluationId);
}
