package com.zxcampus.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.AiInvocationDetailView;
import com.zxcampus.insight.dto.ConfirmAiInvocationRequest;
import com.zxcampus.insight.dto.CreateAiInvocationRequest;
import com.zxcampus.insight.dto.LateResultRequest;
import com.zxcampus.insight.port.AiAttemptStatus;
import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import com.zxcampus.insight.port.AiInvocation;
import com.zxcampus.insight.port.AiInvocationAttempt;
import com.zxcampus.insight.port.AiInvocationRepository;
import com.zxcampus.insight.port.AiInvocationStatus;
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
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;

class AiInvocationServiceTest {

    private final InMemoryAiInvocationRepository repository = new InMemoryAiInvocationRepository();
    private final StubCapabilityPort capabilityPort = new StubCapabilityPort();
    private final InMemoryAiTaskRepository taskRepository = new InMemoryAiTaskRepository();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-23T08:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private final AiTaskService taskService = new AiTaskService(
            taskRepository, Runnable::run, null, java.time.Duration.ofSeconds(120), clock);
    private final AiInvocationService service = new AiInvocationService(
            repository, capabilityPort, taskService, clock);

    @Test
    void createRecordsTraceFieldsAndSimulatedResult() {
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟结果：备课检查"));

        AiInvocationDetailView detail = service.create(request("LESSON_PLAN", "plan-01", "v1.0"));

        assertThat(detail.invocation().status()).isEqualTo("SUCCEEDED");
        assertThat(detail.invocation().bizType()).isEqualTo("LESSON_PLAN");
        assertThat(detail.invocation().bizId()).isEqualTo("plan-01");
        assertThat(detail.invocation().capabilityVersion()).isEqualTo("v1.0");
        assertThat(detail.invocation().inputVersion()).isEqualTo("plan-v3");
        assertThat(detail.invocation().initiatorId()).isEqualTo("teacher-01");
        assertThat(detail.invocation().resultTarget()).isEqualTo("lessonPlan.reviewResult");
        assertThat(detail.invocation().simulated()).isTrue();
        assertThat(detail.invocation().errorCode()).isNull();
        assertThat(detail.attempts()).hasSize(1);
        assertThat(detail.attempts().get(0).attemptNo()).isEqualTo(1);
        assertThat(detail.attempts().get(0).status()).isEqualTo("SUCCEEDED");
        assertThat(detail.attempts().get(0).output()).isEqualTo("模拟结果：备课检查");
        assertThat(detail.attempts().get(0).simulated()).isTrue();
        assertThat(detail.taskId()).isNotNull();
        assertThat(taskService.task(Long.parseLong(detail.taskId())).status()).isEqualTo("SUCCEEDED");
    }

    @Test
    void failureKeepsReasonAndRetryAppendsAttemptWithResult() {
        capabilityPort.enqueue(AiCapabilityResult.failed(true, "TIMEOUT", "模拟：模型响应超时"));
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟结果：第二次成功"));

        AiInvocationDetailView failed = service.create(request("LESSON_PLAN", "plan-02", "v1.0"));
        assertThat(failed.invocation().status()).isEqualTo("FAILED");
        assertThat(failed.invocation().errorCode()).isEqualTo("TIMEOUT");
        assertThat(failed.invocation().errorMessage()).isEqualTo("模拟：模型响应超时");
        long id = Long.parseLong(failed.invocation().id());

        AiInvocationDetailView retried = service.retry(id);

        assertThat(retried.invocation().status()).isEqualTo("SUCCEEDED");
        assertThat(retried.invocation().errorCode()).isNull();
        assertThat(retried.attempts()).hasSize(2);
        assertThat(retried.attempts().get(0).attemptNo()).isEqualTo(1);
        assertThat(retried.attempts().get(0).status()).isEqualTo("FAILED");
        assertThat(retried.attempts().get(0).errorCode()).isEqualTo("TIMEOUT");
        assertThat(retried.attempts().get(0).errorMessage()).isEqualTo("模拟：模型响应超时");
        assertThat(retried.attempts().get(1).attemptNo()).isEqualTo(2);
        assertThat(retried.attempts().get(1).status()).isEqualTo("SUCCEEDED");
        assertThat(retried.attempts().get(1).output()).isEqualTo("模拟结果：第二次成功");
    }

    @Test
    void retryIsRejectedUnlessLastAttemptFailed() {
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟结果"));
        long id = Long.parseLong(service.create(request("LESSON_PLAN", "plan-03", "v1.0")).invocation().id());

        assertThatThrownBy(() -> service.retry(id))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(api.getCode()).isEqualTo("AI_INVOCATION_NOT_RETRYABLE");
                });
        assertThat(repository.findAttempts(id)).hasSize(1);
    }

    @Test
    void confirmAdoptsLatestSuccessAndLateResultIsKeptWithoutOverwriting() {
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟结果：初稿建议"));
        long id = Long.parseLong(service.create(request("LESSON_PLAN", "plan-04", "v1.0")).invocation().id());

        AiInvocationDetailView confirmed = service.confirm(id, new ConfirmAiInvocationRequest("operator-01", null));
        assertThat(confirmed.invocation().status()).isEqualTo("MANUAL_HANDLED");
        assertThat(confirmed.invocation().confirmedBy()).isEqualTo("operator-01");
        assertThat(confirmed.invocation().confirmedAt()).isNotNull();
        assertThat(confirmed.invocation().adoptedOutput()).isEqualTo("模拟结果：初稿建议");
        assertThat(confirmed.invocation().adoptedAttemptId()).isEqualTo(confirmed.attempts().get(0).id());

        AiInvocationDetailView late = service.recordLateResult(id, new LateResultRequest("模拟结果：迟到的结果", true));
        assertThat(late.invocation().status()).isEqualTo("MANUAL_HANDLED");
        assertThat(late.invocation().adoptedOutput()).isEqualTo("模拟结果：初稿建议");
        assertThat(late.invocation().adoptedAttemptId()).isEqualTo(confirmed.attempts().get(0).id());
        assertThat(late.attempts()).hasSize(2);
        assertThat(late.attempts().get(1).attemptNo()).isEqualTo(2);
        assertThat(late.attempts().get(1).lateResult()).isTrue();
        assertThat(late.attempts().get(1).output()).isEqualTo("模拟结果：迟到的结果");
        assertThat(late.attempts().get(1).simulated()).isTrue();
    }

    @Test
    void confirmWithManualOutputAllowsManualContinueWhenFailed() {
        capabilityPort.enqueue(AiCapabilityResult.failed(true, "TIMEOUT", "模拟：模型响应超时"));
        long id = Long.parseLong(service.create(request("LESSON_PLAN", "plan-05", "v1.0")).invocation().id());

        AiInvocationDetailView confirmed = service.confirm(id, new ConfirmAiInvocationRequest("operator-01", "人工填写结论"));

        assertThat(confirmed.invocation().status()).isEqualTo("MANUAL_HANDLED");
        assertThat(confirmed.invocation().adoptedOutput()).isEqualTo("人工填写结论");
        assertThat(confirmed.invocation().adoptedAttemptId()).isNull();
        assertThat(confirmed.invocation().errorCode()).isEqualTo("TIMEOUT");

        AiInvocationDetailView late = service.recordLateResult(id, new LateResultRequest("模拟结果：迟到到达", true));
        assertThat(late.invocation().adoptedOutput()).isEqualTo("人工填写结论");
        assertThat(late.attempts()).hasSize(2);
        assertThat(late.attempts().get(1).lateResult()).isTrue();
    }

    @Test
    void lateResultIsRejectedBeforeManualConfirm() {
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟结果"));
        long id = Long.parseLong(service.create(request("LESSON_PLAN", "plan-06", "v1.0")).invocation().id());

        assertThatThrownBy(() -> service.recordLateResult(id, new LateResultRequest("迟到结果", true)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_INVOCATION_NOT_CONFIRMED"));
        assertThat(repository.findAttempts(id)).hasSize(1);
    }

    @Test
    void confirmingTwiceIsRejected() {
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟结果"));
        long id = Long.parseLong(service.create(request("LESSON_PLAN", "plan-07", "v1.0")).invocation().id());
        service.confirm(id, new ConfirmAiInvocationRequest("operator-01", null));

        assertThatThrownBy(() -> service.confirm(id, new ConfirmAiInvocationRequest("operator-01", null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_INVOCATION_ALREADY_CONFIRMED"));
    }

    @Test
    void capabilityExceptionIsRecordedAsFailureInsteadOfThrowing() {
        capabilityPort.failNextWith(new IllegalStateException("连接被拒绝"));

        AiInvocationDetailView detail = service.create(request("LESSON_PLAN", "plan-08", "v1.0"));

        assertThat(detail.invocation().status()).isEqualTo("FAILED");
        assertThat(detail.invocation().errorCode()).isEqualTo("CAPABILITY_ERROR");
        assertThat(detail.invocation().errorMessage()).contains("连接被拒绝");
        assertThat(detail.invocation().simulated()).isTrue();
        assertThat(detail.attempts()).hasSize(1);
        assertThat(detail.attempts().get(0).status()).isEqualTo("FAILED");
    }

    @Test
    void missingRequiredTraceFieldIsRejected() {
        CreateAiInvocationRequest invalid = new CreateAiInvocationRequest(
                " ", "plan-09", "LESSON_PLAN_REVIEW", "v1.0", null, "teacher-01", null, null);

        assertThatThrownBy(() -> service.create(invalid))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("VALIDATION_ERROR"));
    }

    @Test
    void unknownInvocationReturnsNotFound() {
        assertThatThrownBy(() -> service.detail(9999L))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(api.getCode()).isEqualTo("AI_INVOCATION_NOT_FOUND");
                });
    }

    @Test
    void concurrentAttemptNumberConflictIsRecordedAsFailure() {
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟结果"));
        repository.failNextAttemptSaveWithConflict();

        AiInvocationDetailView detail = service.create(request("LESSON_PLAN", "plan-12", "v1.0"));

        assertThat(detail.invocation().status()).isEqualTo("FAILED");
        assertThat(detail.invocation().errorCode()).isEqualTo("AI_ATTEMPT_CONFLICT");
        assertThat(detail.invocation().errorMessage()).contains("并发");
        assertThat(detail.attempts()).isEmpty();
    }

    @Test
    void listFiltersByBusinessObjectAndStatus() {
        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟结果：A"));
        capabilityPort.enqueue(AiCapabilityResult.failed(true, "TIMEOUT", "模拟：超时"));
        service.create(request("LESSON_PLAN", "plan-10", "v1.0"));
        service.create(request("LESSON_PLAN", "plan-11", "v1.0"));

        assertThat(service.list("LESSON_PLAN", "plan-10", null)).hasSize(1);
        assertThat(service.list("LESSON_PLAN", null, AiInvocationStatus.FAILED)).hasSize(1);
        assertThat(service.list("LESSON_PLAN", null, AiInvocationStatus.FAILED).get(0).bizId()).isEqualTo("plan-11");
        assertThat(service.list(null, null, null)).hasSize(2);
    }

    private static CreateAiInvocationRequest request(String capabilityCode, String bizId, String version) {
        return new CreateAiInvocationRequest(
                "LESSON_PLAN", bizId, capabilityCode, version, "plan-v3",
                "teacher-01", "lessonPlan.reviewResult", "{\"lessonPlanId\":\"plan-01\"}");
    }

    private static final class StubCapabilityPort implements AiCapabilityPort {

        private final Deque<AiCapabilityResult> queued = new ArrayDeque<>();
        private RuntimeException nextException;

        void enqueue(AiCapabilityResult result) {
            queued.add(result);
        }

        void failNextWith(RuntimeException exception) {
            this.nextException = exception;
        }

        @Override
        public boolean simulated() {
            return true;
        }

        @Override
        public AiCapabilityResult invoke(AiCapabilityRequest request) {
            if (nextException != null) {
                RuntimeException toThrow = nextException;
                nextException = null;
                throw toThrow;
            }
            if (!queued.isEmpty()) {
                return queued.poll();
            }
            return AiCapabilityResult.succeeded(true, "模拟结果：默认成功");
        }
    }

    private static final class InMemoryAiInvocationRepository implements AiInvocationRepository {

        private final Map<Long, AiInvocation> invocations = new LinkedHashMap<>();
        private final List<AiInvocationAttempt> attempts = new ArrayList<>();
        private long invocationSeq = 0;
        private long attemptSeq = 0;
        private boolean attemptConflictPending = false;

        void failNextAttemptSaveWithConflict() {
            this.attemptConflictPending = true;
        }

        @Override
        public AiInvocation save(AiInvocation invocation) {
            AiInvocation saved = withId(invocation, ++invocationSeq);
            invocations.put(saved.id(), saved);
            return saved;
        }

        @Override
        public AiInvocation update(AiInvocation invocation) {
            invocations.put(invocation.id(), invocation);
            return invocation;
        }

        @Override
        public Optional<AiInvocation> findById(long id) {
            return Optional.ofNullable(invocations.get(id));
        }

        @Override
        public List<AiInvocation> findAll(String bizType, String bizId, AiInvocationStatus status) {
            return invocations.values().stream()
                    .filter(item -> bizType == null || bizType.equals(item.bizType()))
                    .filter(item -> bizId == null || bizId.equals(item.bizId()))
                    .filter(item -> status == null || status == item.status())
                    .sorted(Comparator.comparing(AiInvocation::id).reversed())
                    .toList();
        }

        @Override
        public AiInvocationAttempt saveAttempt(AiInvocationAttempt attempt) {
            if (attemptConflictPending) {
                attemptConflictPending = false;
                throw new DuplicateKeyException("uk_ai_attempt_invocation_no");
            }
            AiInvocationAttempt saved = new AiInvocationAttempt(
                    ++attemptSeq, attempt.invocationId(), attempt.attemptNo(), attempt.status(),
                    attempt.simulated(), attempt.output(), attempt.errorCode(), attempt.errorMessage(),
                    attempt.lateResult(), attempt.startedAt(), attempt.finishedAt(), attempt.createdAt());
            attempts.add(saved);
            return saved;
        }

        @Override
        public List<AiInvocationAttempt> findAttempts(long invocationId) {
            return attempts.stream()
                    .filter(item -> item.invocationId() == invocationId)
                    .sorted(Comparator.comparingInt(AiInvocationAttempt::attemptNo))
                    .toList();
        }

        private static AiInvocation withId(AiInvocation source, long id) {
            return new AiInvocation(
                    id, source.bizType(), source.bizId(), source.capabilityCode(), source.capabilityVersion(),
                    source.inputVersion(), source.initiatorId(), source.status(), source.resultTarget(),
                    source.inputPayload(), source.errorCode(), source.errorMessage(), source.simulated(),
                    source.adoptedAttemptId(), source.adoptedOutput(), source.confirmedBy(),
                    source.confirmedAt(), source.createdAt(), source.updatedAt());
        }
    }
}
