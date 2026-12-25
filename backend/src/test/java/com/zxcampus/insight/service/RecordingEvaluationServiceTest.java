package com.zxcampus.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.CreateRecordingEvaluationRequest;
import com.zxcampus.insight.dto.RecordingEvaluationView;
import com.zxcampus.insight.dto.WorkflowOperatorRequest;
import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import com.zxcampus.insight.port.RecordingEvaluation;
import com.zxcampus.insight.port.RecordingEvaluationAttempt;
import com.zxcampus.insight.port.RecordingEvaluationRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RecordingEvaluationServiceTest {

    private final InMemoryRecordingEvaluationRepository repository = new InMemoryRecordingEvaluationRepository();
    private final StubCapabilityPort capabilityPort = new StubCapabilityPort();
    private final InMemoryAiTaskRepository taskRepository = new InMemoryAiTaskRepository();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-23T10:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private final AiTaskService taskService = new AiTaskService(
            taskRepository, Runnable::run, null, java.time.Duration.ofSeconds(120), clock);
    private final RecordingEvaluationService service = new RecordingEvaluationService(
            repository, capabilityPort, taskService, clock);

    @Test
    void transcriptThenEvaluationRecordsSourceAndStatus() {
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟转写：课堂讲述……"));
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟评价：教学环节完整……"));

        RecordingEvaluationView view = service.create(request("rec-01", "v1.0", "v1.0"));

        assertThat(view.status()).isEqualTo("EVALUATED");
        assertThat(view.transcriptText()).isEqualTo("模拟转写：课堂讲述……");
        assertThat(view.transcriptVersion()).isEqualTo("v1.0");
        assertThat(view.evaluationOutput()).isEqualTo("模拟评价：教学环节完整……");
        assertThat(view.evaluationVersion()).isEqualTo("v1.0");
        assertThat(view.simulated()).isTrue();
        assertThat(view.transcriptSimulated()).isTrue();
        assertThat(view.evaluationAttempts()).hasSize(1);
        assertThat(view.evaluationAttempts().get(0).status()).isEqualTo("SUCCEEDED");
        assertThat(capabilityPort.requests).hasSize(2);
        assertThat(capabilityPort.requests.get(0).capabilityCode()).isEqualTo("SCREENING_TRANSCRIBE");
        assertThat(capabilityPort.requests.get(1).capabilityCode()).isEqualTo("RECORDING_EVALUATION");
        assertThat(capabilityPort.requests.get(1).inputPayload()).isEqualTo("模拟转写：课堂讲述……");
    }

    @Test
    void realTranscriptAndSimulatedEvaluationAreRecordedSeparately() {
        capabilityPort.enqueue(AiCapabilityResult.succeeded(false, "真实转写：这节课讲解了需求分析与原型评审。"));
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟评价：教学环节完整……"));

        RecordingEvaluationView view = service.create(request("rec-real-01", "v1.0", "v1.0"));

        assertThat(view.status()).isEqualTo("EVALUATED");
        assertThat(view.transcriptSimulated()).isFalse();
        assertThat(view.simulated()).isTrue();
        assertThat(view.transcriptText()).contains("真实转写");
        assertThat(view.evaluationOutput()).contains("模拟评价");
    }

    @Test
    void transcriptFailureRecordsRealSourceFlag() {
        capabilityPort.enqueue(AiCapabilityResult.failed(false, "LFASR_ERROR", "转写超时"));

        RecordingEvaluationView failed = service.create(request("rec-real-02", "v1.0", "v1.0"));

        assertThat(failed.status()).isEqualTo("TRANSCRIBE_FAILED");
        assertThat(failed.transcriptSimulated()).isFalse();
        assertThat(failed.transcriptError()).contains("LFASR_ERROR");
    }

    @Test
    void evaluationFailureKeepsTranscriptAndRetryOnlyEvaluatesAgain() {
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟转写：课堂讲述……"));
        capabilityPort.enqueue(AiCapabilityResult.failed(true, "TIMEOUT", "模拟：评价服务超时"));
        RecordingEvaluationView failed = service.create(request("rec-02", "v1.0", "v1.0"));

        assertThat(failed.status()).isEqualTo("EVAL_FAILED");
        assertThat(failed.transcriptText()).isEqualTo("模拟转写：课堂讲述……");
        assertThat(failed.transcriptVersion()).isEqualTo("v1.0");
        assertThat(failed.evaluationError()).contains("TIMEOUT");
        assertThat(failed.evaluationOutput()).isNull();
        assertThat(failed.evaluationAttempts()).hasSize(1);
        assertThat(failed.evaluationAttempts().get(0).status()).isEqualTo("FAILED");

        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟评价：重试成功"));
        RecordingEvaluationView retried = service.retryEvaluation(failed.id(), new WorkflowOperatorRequest("operator-01"));

        assertThat(retried.status()).isEqualTo("EVALUATED");
        assertThat(retried.transcriptText()).isEqualTo("模拟转写：课堂讲述……");
        assertThat(retried.evaluationOutput()).isEqualTo("模拟评价：重试成功");
        assertThat(retried.evaluationError()).isNull();
        assertThat(retried.evaluationAttempts()).hasSize(2);
        assertThat(retried.evaluationAttempts().get(0).status()).isEqualTo("FAILED");
        assertThat(retried.evaluationAttempts().get(1).attemptNo()).isEqualTo(2);
        assertThat(retried.evaluationAttempts().get(1).status()).isEqualTo("SUCCEEDED");
        long transcribeCalls = capabilityPort.requests.stream()
                .filter(request -> "SCREENING_TRANSCRIBE".equals(request.capabilityCode())).count();
        assertThat(transcribeCalls).isEqualTo(1);
    }

    @Test
    void retryEvaluationRejectedUnlessLastEvaluationFailed() {
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟转写"));
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟评价"));
        RecordingEvaluationView evaluated = service.create(request("rec-03", "v1.0", "v1.0"));

        assertThatThrownBy(() -> service.retryEvaluation(evaluated.id(), new WorkflowOperatorRequest("operator-01")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_EVALUATION_NOT_RETRYABLE"));
    }

    @Test
    void transcribeFailureBlocksEvaluationUntilTranscribeSucceeds() {
        capabilityPort.enqueue(AiCapabilityResult.failed(true, "TRANSCRIBE_TIMEOUT", "模拟：转写超时"));
        RecordingEvaluationView failed = service.create(request("rec-04", "v1.0", "v1.0"));

        assertThat(failed.status()).isEqualTo("TRANSCRIBE_FAILED");
        assertThat(failed.transcriptError()).contains("TRANSCRIBE_TIMEOUT");
        assertThat(failed.evaluationAttempts()).isEmpty();
        assertThat(capabilityPort.requests).hasSize(1);
        assertThat(capabilityPort.requests.get(0).capabilityCode()).isEqualTo("SCREENING_TRANSCRIBE");

        assertThatThrownBy(() -> service.evaluate(failed.id(), new WorkflowOperatorRequest("operator-01")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_EVALUATION_NOT_READY"));

        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟转写：重试成功"));
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟评价：转写成功后评价"));
        RecordingEvaluationView retried = service.retryTranscribe(failed.id(), new WorkflowOperatorRequest("operator-01"));

        assertThat(retried.status()).isEqualTo("EVALUATED");
        assertThat(retried.transcriptError()).isNull();
        assertThat(retried.transcriptText()).isEqualTo("模拟转写：重试成功");
        assertThat(retried.evaluationOutput()).isEqualTo("模拟评价：转写成功后评价");
        assertThat(retried.evaluationAttempts()).hasSize(1);
    }

    @Test
    void missingRecordingIdAndUnknownRecordAreRejected() {
        assertThatThrownBy(() -> service.create(new CreateRecordingEvaluationRequest(
                " ", null, null, null, null, "operator-01")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("VALIDATION_ERROR"));
        assertThatThrownBy(() -> service.detail(999L))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("RECORDING_EVALUATION_NOT_FOUND"));
    }

    private static CreateRecordingEvaluationRequest request(
            String recordingId, String transcriptVersion, String evaluateVersion) {
        return new CreateRecordingEvaluationRequest(
                recordingId, "session-2026-12-23-01", "教学目标：掌握二次函数图像",
                transcriptVersion, evaluateVersion, "teacher-01");
    }

    private static final class StubCapabilityPort implements AiCapabilityPort {

        private final Deque<AiCapabilityResult> queued = new ArrayDeque<>();
        final List<AiCapabilityRequest> requests = new ArrayList<>();

        void enqueue(AiCapabilityResult result) {
            queued.add(result);
        }

        @Override
        public boolean simulated() {
            return true;
        }

        @Override
        public AiCapabilityResult invoke(AiCapabilityRequest request) {
            requests.add(request);
            return queued.isEmpty() ? AiCapabilityResult.succeeded(true, "模拟结果：默认成功") : queued.poll();
        }
    }

    private static final class InMemoryRecordingEvaluationRepository implements RecordingEvaluationRepository {

        private final Map<Long, RecordingEvaluation> evaluations = new LinkedHashMap<>();
        private final List<RecordingEvaluationAttempt> attempts = new ArrayList<>();
        private final AtomicLong evaluationSeq = new AtomicLong();
        private final AtomicLong attemptSeq = new AtomicLong();

        @Override
        public RecordingEvaluation save(RecordingEvaluation evaluation) {
            RecordingEvaluation saved = new RecordingEvaluation(evaluationSeq.incrementAndGet(),
                    evaluation.recordingId(), evaluation.sessionRef(), evaluation.teachingRequirement(),
                    evaluation.status(), evaluation.transcriptText(), evaluation.transcriptVersion(),
                    evaluation.transcriptError(), evaluation.transcriptSimulated(),
                    evaluation.evaluationOutput(), evaluation.evaluationVersion(),
                    evaluation.evaluationError(), evaluation.simulated(), evaluation.createdBy(),
                    evaluation.createdAt(), evaluation.updatedAt());
            evaluations.put(saved.id(), saved);
            return saved;
        }

        @Override
        public RecordingEvaluation update(RecordingEvaluation evaluation) {
            evaluations.put(evaluation.id(), evaluation);
            return evaluation;
        }

        @Override
        public Optional<RecordingEvaluation> findById(long id) {
            return Optional.ofNullable(evaluations.get(id));
        }

        @Override
        public List<RecordingEvaluation> findAll(String recordingId) {
            return evaluations.values().stream()
                    .filter(item -> recordingId == null || recordingId.equals(item.recordingId()))
                    .sorted(Comparator.comparing(RecordingEvaluation::id).reversed())
                    .toList();
        }

        @Override
        public RecordingEvaluationAttempt saveAttempt(RecordingEvaluationAttempt attempt) {
            RecordingEvaluationAttempt saved = new RecordingEvaluationAttempt(attemptSeq.incrementAndGet(),
                    attempt.evaluationId(), attempt.attemptNo(), attempt.status(), attempt.simulated(),
                    attempt.output(), attempt.errorMessage(), attempt.createdAt());
            attempts.add(saved);
            return saved;
        }

        @Override
        public List<RecordingEvaluationAttempt> findAttempts(long evaluationId) {
            return attempts.stream()
                    .filter(item -> item.evaluationId() == evaluationId)
                    .sorted(Comparator.comparingInt(RecordingEvaluationAttempt::attemptNo))
                    .toList();
        }
    }
}
