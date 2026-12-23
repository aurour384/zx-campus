package com.zxcampus.insight.service;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.CreateRecordingEvaluationRequest;
import com.zxcampus.insight.dto.RecordingEvaluationAttemptView;
import com.zxcampus.insight.dto.RecordingEvaluationView;
import com.zxcampus.insight.dto.WorkflowOperatorRequest;
import com.zxcampus.insight.port.AiAttemptStatus;
import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import com.zxcampus.insight.port.RecordingEvaluation;
import com.zxcampus.insight.port.RecordingEvaluationAttempt;
import com.zxcampus.insight.port.RecordingEvaluationRepository;
import com.zxcampus.insight.port.RecordingEvaluationStatus;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 录屏转写与教学评价（丙06 · 3.9 · I05、I04）。
 * 录屏上传、存储与回看由丁模块负责，本服务只接收录屏引用并维护处理状态：
 * 转写成功后才会评价；评价失败只重试评价，不重复上传视频也不重新转写。
 */
@Service
public class RecordingEvaluationService {

    private static final ZoneId CST = ZoneId.of("Asia/Shanghai");
    private static final String DEFAULT_VERSION = "v1.0";
    private static final String TRANSCRIBE_CAPABILITY = "SCREENING_TRANSCRIBE";
    private static final String EVALUATE_CAPABILITY = "RECORDING_EVALUATION";

    private final RecordingEvaluationRepository repository;
    private final AiCapabilityPort capabilityPort;
    private final Clock clock;

    @Autowired
    public RecordingEvaluationService(RecordingEvaluationRepository repository, AiCapabilityPort capabilityPort) {
        this(repository, capabilityPort, Clock.system(CST));
    }

    RecordingEvaluationService(RecordingEvaluationRepository repository, AiCapabilityPort capabilityPort, Clock clock) {
        this.repository = repository;
        this.capabilityPort = capabilityPort;
        this.clock = clock;
    }

    @Transactional
    public RecordingEvaluationView create(CreateRecordingEvaluationRequest request) {
        String recordingId = requireText(request.recordingId(), "recordingId");
        String operator = requireText(request.operator(), "operator");
        String transcriptVersion = versionOrDefault(request.transcriptVersion());
        String evaluateVersion = versionOrDefault(request.evaluateVersion());
        RecordingEvaluation saved = repository.save(RecordingEvaluation.starting(
                recordingId, trimToNull(request.sessionRef()), trimToNull(request.teachingRequirement()),
                operator, now()));
        return transcribe(saved, transcriptVersion, evaluateVersion);
    }

    @Transactional(readOnly = true)
    public List<RecordingEvaluationView> list(String recordingId) {
        return repository.findAll(trimToNull(recordingId)).stream()
                .map(evaluation -> detailOf(evaluation))
                .toList();
    }

    @Transactional(readOnly = true)
    public RecordingEvaluationView detail(long id) {
        return detailOf(requireEvaluation(id));
    }

    @Transactional
    public RecordingEvaluationView evaluate(long id, WorkflowOperatorRequest request) {
        RecordingEvaluation evaluation = requireEvaluation(id);
        requireText(request.operator(), "operator");
        if (evaluation.status() != RecordingEvaluationStatus.TRANSCRIBE_SUCCEEDED
                && evaluation.status() != RecordingEvaluationStatus.EVAL_FAILED) {
            throw ApiException.badRequest("AI_EVALUATION_NOT_READY", "转写成功后才能评价");
        }
        return evaluateInternal(evaluation, versionOrDefault(evaluation.evaluationVersion()));
    }

    @Transactional
    public RecordingEvaluationView retryEvaluation(long id, WorkflowOperatorRequest request) {
        RecordingEvaluation evaluation = requireEvaluation(id);
        requireText(request.operator(), "operator");
        if (evaluation.status() != RecordingEvaluationStatus.EVAL_FAILED) {
            throw ApiException.badRequest("AI_EVALUATION_NOT_RETRYABLE", "只有评价失败的记录可以重试评价");
        }
        return evaluateInternal(evaluation, versionOrDefault(evaluation.evaluationVersion()));
    }

    @Transactional
    public RecordingEvaluationView retryTranscribe(long id, WorkflowOperatorRequest request) {
        RecordingEvaluation evaluation = requireEvaluation(id);
        requireText(request.operator(), "operator");
        if (evaluation.status() != RecordingEvaluationStatus.TRANSCRIBE_FAILED) {
            throw ApiException.badRequest("AI_TRANSCRIBE_NOT_RETRYABLE", "只有转写失败的记录可以重试转写");
        }
        return transcribe(evaluation, versionOrDefault(evaluation.transcriptVersion()), DEFAULT_VERSION);
    }

    private RecordingEvaluationView transcribe(
            RecordingEvaluation evaluation, String transcriptVersion, String evaluateVersion) {
        AiCapabilityResult result = invokeCapability(new AiCapabilityRequest(
                "RECORDING_TRANSCRIPT", evaluation.recordingId(), TRANSCRIBE_CAPABILITY, transcriptVersion,
                evaluation.sessionRef(), evaluation.teachingRequirement()));
        LocalDateTime now = now();
        if (!result.success()) {
            RecordingEvaluation failed = repository.update(evaluation.withTranscriptFailure(
                    failureText(result), transcriptVersion, result.simulated(), now));
            return detailOf(failed);
        }
        RecordingEvaluation transcribed = repository.update(evaluation.withTranscriptSuccess(
                result.output(), transcriptVersion, result.simulated(), now));
        return evaluateInternal(transcribed, evaluateVersion);
    }

    private RecordingEvaluationView evaluateInternal(RecordingEvaluation evaluation, String evaluateVersion) {
        AiCapabilityResult result = invokeCapability(new AiCapabilityRequest(
                "RECORDING_EVALUATION", evaluation.recordingId(), EVALUATE_CAPABILITY, evaluateVersion,
                evaluation.transcriptVersion(), evaluation.transcriptText()));
        LocalDateTime now = now();
        int attemptNo = nextAttemptNo(repository.findAttempts(evaluation.id()));
        AiAttemptStatus attemptStatus = result.success() ? AiAttemptStatus.SUCCEEDED : AiAttemptStatus.FAILED;
        repository.saveAttempt(new RecordingEvaluationAttempt(
                null, evaluation.id(), attemptNo, attemptStatus, result.simulated(),
                result.success() ? result.output() : null,
                result.success() ? null : failureText(result), now));
        RecordingEvaluation updated = result.success()
                ? repository.update(evaluation.withEvaluationSuccess(
                        result.output(), evaluateVersion, result.simulated(), now))
                : repository.update(evaluation.withEvaluationFailure(
                        failureText(result), evaluateVersion, result.simulated(), now));
        return detailOf(updated);
    }

    private RecordingEvaluationView detailOf(RecordingEvaluation evaluation) {
        List<RecordingEvaluationAttemptView> attempts = repository.findAttempts(evaluation.id()).stream()
                .map(RecordingEvaluationAttemptView::from)
                .toList();
        return RecordingEvaluationView.from(evaluation, attempts);
    }

    private AiCapabilityResult invokeCapability(AiCapabilityRequest request) {
        try {
            AiCapabilityResult result = capabilityPort.invoke(request);
            if (result == null) {
                return AiCapabilityResult.failed(capabilityPort.simulated(), "EMPTY_RESULT", "能力服务未返回结果");
            }
            return result;
        } catch (RuntimeException ex) {
            String detail = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            return AiCapabilityResult.failed(capabilityPort.simulated(), "CAPABILITY_ERROR", "调用能力服务异常：" + detail);
        }
    }

    private RecordingEvaluation requireEvaluation(long id) {
        return repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("RECORDING_EVALUATION_NOT_FOUND", "录屏评价记录不存在"));
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private static int nextAttemptNo(List<RecordingEvaluationAttempt> attempts) {
        return attempts.stream().mapToInt(RecordingEvaluationAttempt::attemptNo).max().orElse(0) + 1;
    }

    private static String failureText(AiCapabilityResult result) {
        String code = result.errorCode() == null ? "UNKNOWN_ERROR" : result.errorCode();
        String message = result.errorMessage() == null ? "能力调用失败" : result.errorMessage();
        String text = code + "：" + message;
        return text.length() > 512 ? text.substring(0, 512) : text;
    }

    private static String versionOrDefault(String version) {
        return version == null || version.isBlank() ? DEFAULT_VERSION : version.trim();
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
