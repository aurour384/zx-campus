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
import com.zxcampus.insight.port.AiTask;
import com.zxcampus.insight.port.AiTaskCompletion;
import com.zxcampus.insight.port.AiTaskHandler;
import com.zxcampus.insight.port.AiTaskStatus;
import com.zxcampus.insight.port.AiTaskType;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 丙03 · I11 统一调用入口与追溯。
 * 发起与重试均先写入调用记录并入队 MySQL 任务表（insight_ai_task），立即返回任务编号，
 * 由有界线程池异步执行能力调用；执行结果保留各次尝试与原因。
 */
@Service
public class AiInvocationService {

    private static final ZoneId CST = ZoneId.of("Asia/Shanghai");

    private final AiInvocationRepository repository;
    private final AiCapabilityPort capabilityPort;
    private final AiTaskService taskService;
    private final Clock clock;

    @Autowired
    public AiInvocationService(AiInvocationRepository repository, AiCapabilityPort capabilityPort,
            AiTaskService taskService) {
        this(repository, capabilityPort, taskService, Clock.system(CST));
    }

    AiInvocationService(AiInvocationRepository repository, AiCapabilityPort capabilityPort,
            AiTaskService taskService, Clock clock) {
        this.repository = repository;
        this.capabilityPort = capabilityPort;
        this.taskService = taskService;
        this.clock = clock;
        taskService.register(AiTaskType.AI_INVOCATION, new AiTaskHandler() {
            @Override
            public void execute(AiTask task, AiTaskCompletion completion) {
                executeInvocationTask(task, completion);
            }

            @Override
            public void onTaskFailed(AiTask task, String errorCode, String errorMessage) {
                failInvocationTask(task, errorCode, errorMessage);
            }
        });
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
        AiInvocation saved = repository.save(pending);
        AiTask task = taskService.enqueue(AiTaskType.AI_INVOCATION, String.valueOf(saved.id()), null);
        return detail(saved.id(), String.valueOf(task.id()));
    }

    @Transactional
    public AiInvocationDetailView retry(long id) {
        AiInvocation invocation = requireInvocation(id);
        if (invocation.status() != AiInvocationStatus.FAILED) {
            throw ApiException.badRequest("AI_INVOCATION_NOT_RETRYABLE", "只有失败的调用可以重试");
        }
        repository.update(invocation.withProcessing(now()));
        AiTask task = taskService.enqueue(AiTaskType.AI_INVOCATION, String.valueOf(id), null);
        return detail(id, String.valueOf(task.id()));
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
        String taskId = taskService.latestTask(AiTaskType.AI_INVOCATION, String.valueOf(id))
                .map(view -> view.id()).orElse(null);
        return detail(id, taskId);
    }

    private AiInvocationDetailView detail(long id, String taskId) {
        AiInvocation invocation = requireInvocation(id);
        List<AiAttemptView> attempts = repository.findAttempts(id).stream()
                .map(AiAttemptView::from)
                .toList();
        return new AiInvocationDetailView(AiInvocationView.from(invocation), attempts, taskId);
    }

    /**
     * 异步执行一次调用：调用能力 → 条件完成任务（若已被超时回收则丢弃迟到结果）→ 写尝试与调用状态。
     * 人工确认后迟到的结果单独留存（lateResult=true），不覆盖确认版。
     */
    private void executeInvocationTask(AiTask task, AiTaskCompletion completion) {
        long id = Long.parseLong(task.bizRef());
        AiInvocation invocation = requireInvocation(id);
        LocalDateTime startedAt = now();
        repository.update(invocation.withProcessing(startedAt));
        AiCapabilityResult result = invokeCapability(invocation);
        LocalDateTime finishedAt = now();
        int attemptNo = nextAttemptNo(repository.findAttempts(id));
        AiInvocationAttempt attempt = result.success()
                ? new AiInvocationAttempt(null, id, attemptNo, AiAttemptStatus.SUCCEEDED,
                        result.simulated(), result.output(), null, null, false, startedAt, finishedAt, finishedAt)
                : new AiInvocationAttempt(null, id, attemptNo, AiAttemptStatus.FAILED,
                        result.simulated(), null,
                        result.errorCode() == null ? "UNKNOWN_ERROR" : result.errorCode(),
                        result.errorMessage() == null ? "能力调用失败" : result.errorMessage(),
                        false, startedAt, finishedAt, finishedAt);
        if (!completion.complete(AiTaskStatus.SUCCEEDED, null, null)) {
            return;
        }
        AiInvocation latest = requireInvocation(id);
        if (latest.status() == AiInvocationStatus.MANUAL_HANDLED) {
            AiInvocationAttempt late = new AiInvocationAttempt(null, id, attemptNo, attempt.status(),
                    attempt.simulated(), attempt.output(), attempt.errorCode(), attempt.errorMessage(),
                    true, startedAt, finishedAt, finishedAt);
            saveAttemptOrConflict(late);
            return;
        }
        try {
            saveAttemptOrConflict(attempt);
        } catch (ApiException ex) {
            repository.update(latest.withAttemptResult(AiInvocationStatus.FAILED,
                    "AI_ATTEMPT_CONFLICT", "该调用正在被并发处理，请稍后重试", result.simulated(), finishedAt));
            return;
        }
        AiInvocation updated = result.success()
                ? latest.withAttemptResult(AiInvocationStatus.SUCCEEDED, null, null, result.simulated(), finishedAt)
                : latest.withAttemptResult(AiInvocationStatus.FAILED,
                        attempt.errorCode(), attempt.errorMessage(), result.simulated(), finishedAt);
        repository.update(updated);
    }

    private void failInvocationTask(AiTask task, String errorCode, String errorMessage) {
        long id = Long.parseLong(task.bizRef());
        repository.findById(id).ifPresent(invocation -> {
            if (invocation.status() == AiInvocationStatus.PENDING
                    || invocation.status() == AiInvocationStatus.PROCESSING) {
                repository.update(invocation.withAttemptResult(AiInvocationStatus.FAILED,
                        errorCode, errorMessage, invocation.simulated(), now()));
            }
        });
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
