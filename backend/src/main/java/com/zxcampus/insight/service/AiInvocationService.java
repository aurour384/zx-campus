package com.zxcampus.insight.service;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.AiAttemptView;
import com.zxcampus.insight.dto.AiInvocationDetailView;
import com.zxcampus.insight.dto.AiInvocationView;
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
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiInvocationService {

    private static final ZoneId CST = ZoneId.of("Asia/Shanghai");

    private final AiInvocationRepository repository;
    private final AiCapabilityPort capabilityPort;
    private final Clock clock;

    @Autowired
    public AiInvocationService(AiInvocationRepository repository, AiCapabilityPort capabilityPort) {
        this(repository, capabilityPort, Clock.system(CST));
    }

    AiInvocationService(AiInvocationRepository repository, AiCapabilityPort capabilityPort, Clock clock) {
        this.repository = repository;
        this.capabilityPort = capabilityPort;
        this.clock = clock;
    }

    @Transactional
    public AiInvocationDetailView create(CreateAiInvocationRequest request) {
        AiInvocation pending = AiInvocation.pending(
                requireText(request.bizType(), "bizType"),
                requireText(request.bizId(), "bizId"),
                requireText(request.capabilityCode(), "capabilityCode"),
                requireText(request.capabilityVersion(), "capabilityVersion"),
                trimToNull(request.inputVersion()),
                requireText(request.initiatorId(), "initiatorId"),
                trimToNull(request.resultTarget()),
                trimToNull(request.inputPayload()),
                now());
        return execute(repository.save(pending));
    }

    @Transactional
    public AiInvocationDetailView retry(long id) {
        AiInvocation invocation = requireInvocation(id);
        if (invocation.status() != AiInvocationStatus.FAILED) {
            throw ApiException.badRequest("AI_INVOCATION_NOT_RETRYABLE", "只有失败的调用可以重试");
        }
        return execute(invocation);
    }

    @Transactional
    public AiInvocationDetailView confirm(long id, ConfirmAiInvocationRequest request) {
        AiInvocation invocation = requireInvocation(id);
        String operator = requireText(request.operator(), "operator");
        if (invocation.status() == AiInvocationStatus.MANUAL_HANDLED) {
            throw ApiException.badRequest("AI_INVOCATION_ALREADY_CONFIRMED", "该调用已人工确认，无需重复确认");
        }
        AiInvocationAttempt latestSuccess = repository.findAttempts(id).stream()
                .filter(attempt -> attempt.status() == AiAttemptStatus.SUCCEEDED && !attempt.lateResult())
                .reduce((first, second) -> second)
                .orElse(null);
        boolean manualOutputProvided = request.output() != null && !request.output().isBlank();
        String adoptedOutput = manualOutputProvided
                ? request.output()
                : (latestSuccess == null ? null : latestSuccess.output());
        Long adoptedAttemptId = manualOutputProvided || latestSuccess == null ? null : latestSuccess.id();
        repository.update(invocation.withConfirmation(adoptedAttemptId, adoptedOutput, operator, now()));
        return detail(id);
    }

    @Transactional
    public AiInvocationDetailView recordLateResult(long id, LateResultRequest request) {
        AiInvocation invocation = requireInvocation(id);
        if (invocation.status() != AiInvocationStatus.MANUAL_HANDLED) {
            throw ApiException.badRequest("AI_INVOCATION_NOT_CONFIRMED", "仅在人工确认后迟到的结果才单独留存");
        }
        String output = requireText(request.output(), "output");
        List<AiInvocationAttempt> attempts = repository.findAttempts(id);
        LocalDateTime now = now();
        saveAttemptOrConflict(new AiInvocationAttempt(
                null, id, nextAttemptNo(attempts), AiAttemptStatus.SUCCEEDED,
                Boolean.TRUE.equals(request.simulated()), output, null, null, true, now, now, now));
        return detail(id);
    }

    @Transactional(readOnly = true)
    public List<AiInvocationView> list(String bizType, String bizId, AiInvocationStatus status) {
        return repository.findAll(trimToNull(bizType), trimToNull(bizId), status).stream()
                .map(AiInvocationView::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AiInvocationDetailView detail(long id) {
        AiInvocation invocation = requireInvocation(id);
        List<AiAttemptView> attempts = repository.findAttempts(id).stream()
                .map(AiAttemptView::from)
                .toList();
        return new AiInvocationDetailView(AiInvocationView.from(invocation), attempts);
    }

    private AiInvocationDetailView execute(AiInvocation invocation) {
        LocalDateTime startedAt = now();
        AiInvocation processing = repository.update(invocation.withProcessing(startedAt));
        AiCapabilityResult result = invokeCapability(processing);
        LocalDateTime finishedAt = now();
        int attemptNo = nextAttemptNo(repository.findAttempts(processing.id()));
        AiInvocationAttempt attempt = result.success()
                ? new AiInvocationAttempt(null, processing.id(), attemptNo, AiAttemptStatus.SUCCEEDED,
                        result.simulated(), result.output(), null, null, false, startedAt, finishedAt, finishedAt)
                : new AiInvocationAttempt(null, processing.id(), attemptNo, AiAttemptStatus.FAILED,
                        result.simulated(), null,
                        result.errorCode() == null ? "UNKNOWN_ERROR" : result.errorCode(),
                        result.errorMessage() == null ? "能力调用失败" : result.errorMessage(),
                        false, startedAt, finishedAt, finishedAt);
        saveAttemptOrConflict(attempt);
        AiInvocation updated = result.success()
                ? processing.withAttemptResult(AiInvocationStatus.SUCCEEDED, null, null, result.simulated(), finishedAt)
                : processing.withAttemptResult(AiInvocationStatus.FAILED,
                        attempt.errorCode(), attempt.errorMessage(), result.simulated(), finishedAt);
        repository.update(updated);
        return detail(processing.id());
    }

    private AiCapabilityResult invokeCapability(AiInvocation invocation) {
        try {
            AiCapabilityResult result = capabilityPort.invoke(new AiCapabilityRequest(
                    invocation.bizType(), invocation.bizId(), invocation.capabilityCode(),
                    invocation.capabilityVersion(), invocation.inputVersion(), invocation.inputPayload()));
            if (result == null) {
                return AiCapabilityResult.failed(capabilityPort.simulated(), "EMPTY_RESULT", "能力服务未返回结果");
            }
            return result;
        } catch (RuntimeException ex) {
            String detail = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            return AiCapabilityResult.failed(capabilityPort.simulated(), "CAPABILITY_ERROR", "调用能力服务异常：" + detail);
        }
    }

    private AiInvocation requireInvocation(long id) {
        return repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("AI_INVOCATION_NOT_FOUND", "AI 调用记录不存在"));
    }

    private AiInvocationAttempt saveAttemptOrConflict(AiInvocationAttempt attempt) {
        try {
            return repository.saveAttempt(attempt);
        } catch (DuplicateKeyException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "AI_ATTEMPT_CONFLICT", "该调用正在被并发处理，请稍后重试");
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private static int nextAttemptNo(List<AiInvocationAttempt> attempts) {
        return attempts.stream().mapToInt(AiInvocationAttempt::attemptNo).max().orElse(0) + 1;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", field + " 不能为空");
        }
        return value.trim();
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
