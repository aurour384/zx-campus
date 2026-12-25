package com.zxcampus.insight.service;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.AiTaskView;
import com.zxcampus.insight.dto.CreateRecordingEvaluationRequest;
import com.zxcampus.insight.dto.RecordingEvaluationAttemptView;
import com.zxcampus.insight.dto.RecordingEvaluationView;
import com.zxcampus.insight.dto.WorkflowOperatorRequest;
import com.zxcampus.insight.port.AiAttemptStatus;
import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import com.zxcampus.insight.port.AiTask;
import com.zxcampus.insight.port.AiTaskCompletion;
import com.zxcampus.insight.port.AiTaskHandler;
import com.zxcampus.insight.port.AiTaskStatus;
import com.zxcampus.insight.port.AiTaskType;
import com.zxcampus.insight.port.RecordingEvaluation;
import com.zxcampus.insight.port.RecordingEvaluationAttempt;
import com.zxcampus.insight.port.RecordingEvaluationRepository;
import com.zxcampus.insight.port.RecordingEvaluationStatus;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 录屏转写与教学评价（丙06 · 3.9 · I05、I04）。
 * 录屏上传、存储与回看由丁模块负责，本服务只接收录屏引用并维护处理状态：
 * 转写成功后才会评价；评价失败只重试评价，不重复上传视频也不重新转写。
 * 转写、评价与重试均入队 MySQL 任务表，先返回任务编号，由有界线程池异步执行。
 */
@Service
public class RecordingEvaluationService {

    private static final ZoneId CST = ZoneId.of("Asia/Shanghai");
    private static final String DEFAULT_VERSION = "v1.0";
    private static final String TRANSCRIBE_CAPABILITY = "SCREENING_TRANSCRIBE";
    private static final String EVALUATE_CAPABILITY = "RECORDING_EVALUATION";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final RecordingEvaluationRepository repository;
    private final AiCapabilityPort capabilityPort;
    private final AiTaskService taskService;
    private final Clock clock;

    @Autowired
    public RecordingEvaluationService(RecordingEvaluationRepository repository, AiCapabilityPort capabilityPort,
            AiTaskService taskService) {
        this(repository, capabilityPort, taskService, Clock.system(CST));
    }

    RecordingEvaluationService(RecordingEvaluationRepository repository, AiCapabilityPort capabilityPort,
            AiTaskService taskService, Clock clock) {
        this.repository = repository;
        this.capabilityPort = capabilityPort;
        this.taskService = taskService;
        this.clock = clock;
        taskService.register(AiTaskType.RECORDING_TRANSCRIBE, new AiTaskHandler() {
            @Override
            public void execute(AiTask task, AiTaskCompletion completion) {
                executeTranscribeTask(task, completion);
            }

            @Override
            public void onTaskFailed(AiTask task, String errorCode, String errorMessage) {
                failTranscribeTask(task, errorCode, errorMessage);
            }
        });
        taskService.register(AiTaskType.RECORDING_EVALUATION, new AiTaskHandler() {
            @Override
            public void execute(AiTask task, AiTaskCompletion completion) {
                executeEvaluateTask(task, completion);
            }

            @Override
            public void onTaskFailed(AiTask task, String errorCode, String errorMessage) {
                failEvaluateTask(task, errorCode, errorMessage);
            }
        });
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
        AiTask task = taskService.enqueue(AiTaskType.RECORDING_TRANSCRIBE, String.valueOf(saved.id()),
                params(transcriptVersion, evaluateVersion));
        return detailOf(requireEvaluation(saved.id()), String.valueOf(task.id()));
    }

    @Transactional(readOnly = true)
    public List<RecordingEvaluationView> list(String recordingId) {
        return repository.findAll(trimToNull(recordingId)).stream()
                .map(evaluation -> detailOf(evaluation, latestTaskId(evaluation.id())))
                .toList();
    }

    @Transactional(readOnly = true)
    public RecordingEvaluationView detail(long id) {
        RecordingEvaluation evaluation = requireEvaluation(id);
        return detailOf(evaluation, latestTaskId(id));
    }

    @Transactional
    public RecordingEvaluationView evaluate(long id, WorkflowOperatorRequest request) {
        RecordingEvaluation evaluation = requireEvaluation(id);
        requireText(request.operator(), "operator");
        if (evaluation.status() != RecordingEvaluationStatus.TRANSCRIBE_SUCCEEDED
                && evaluation.status() != RecordingEvaluationStatus.EVAL_FAILED) {
            throw ApiException.badRequest("AI_EVALUATION_NOT_READY", "转写成功后才能评价");
        }
        AiTask task = taskService.enqueue(AiTaskType.RECORDING_EVALUATION, String.valueOf(id),
                params(null, versionOrDefault(evaluation.evaluationVersion())));
        return detailOf(requireEvaluation(id), String.valueOf(task.id()));
    }

    @Transactional
    public RecordingEvaluationView retryEvaluation(long id, WorkflowOperatorRequest request) {
        RecordingEvaluation evaluation = requireEvaluation(id);
        requireText(request.operator(), "operator");
        if (evaluation.status() != RecordingEvaluationStatus.EVAL_FAILED) {
            throw ApiException.badRequest("AI_EVALUATION_NOT_RETRYABLE", "只有评价失败的记录可以重试评价");
        }
        AiTask task = taskService.enqueue(AiTaskType.RECORDING_EVALUATION, String.valueOf(id),
                params(null, versionOrDefault(evaluation.evaluationVersion())));
        return detailOf(requireEvaluation(id), String.valueOf(task.id()));
    }

    @Transactional
    public RecordingEvaluationView retryTranscribe(long id, WorkflowOperatorRequest request) {
        RecordingEvaluation evaluation = requireEvaluation(id);
        requireText(request.operator(), "operator");
        if (evaluation.status() != RecordingEvaluationStatus.TRANSCRIBE_FAILED) {
            throw ApiException.badRequest("AI_TRANSCRIBE_NOT_RETRYABLE", "只有转写失败的记录可以重试转写");
        }
        RecordingEvaluation reset = repository.update(evaluation.withTranscribing(now()));
        AiTask task = taskService.enqueue(AiTaskType.RECORDING_TRANSCRIBE, String.valueOf(id),
                params(versionOrDefault(evaluation.transcriptVersion()), DEFAULT_VERSION));
        return detailOf(requireEvaluation(id), String.valueOf(task.id()));
    }

    /** 转写任务：转写失败写 TRANSCRIBE_FAILED；成功写转写文本并入队评价任务（先返回任务编号，不在此同步评价）。 */
    private void executeTranscribeTask(AiTask task, AiTaskCompletion completion) {
        long id = Long.parseLong(task.bizRef());
        RecordingEvaluation evaluation = requireEvaluation(id);
        JsonNode params = parseParams(task.params());
        String transcriptVersion = versionOrDefault(text(params, "transcriptVersion"));
        String evaluateVersion = versionOrDefault(text(params, "evaluateVersion"));
        AiCapabilityResult result = invokeCapability(new AiCapabilityRequest(
                "RECORDING_TRANSCRIPT", evaluation.recordingId(), TRANSCRIBE_CAPABILITY, transcriptVersion,
                evaluation.sessionRef(), evaluation.teachingRequirement()));
        if (!completion.complete(AiTaskStatus.SUCCEEDED, null, null)) {
            return;
        }
        LocalDateTime now = now();
        if (!result.success()) {
            repository.update(evaluation.withTranscriptFailure(
                    failureText(result), transcriptVersion, result.simulated(), now));
            return;
        }
        repository.update(evaluation.withTranscriptSuccess(
                result.output(), transcriptVersion, result.simulated(), now));
        taskService.enqueue(AiTaskType.RECORDING_EVALUATION, task.bizRef(), params(null, evaluateVersion));
    }

    /** 评价任务：仅当记录仍处于可评价状态时写入结果（重复/迟到执行不重复写）；评价失败只落评价失败。 */
    private void executeEvaluateTask(AiTask task, AiTaskCompletion completion) {
        long id = Long.parseLong(task.bizRef());
        RecordingEvaluation evaluation = requireEvaluation(id);
        if (evaluation.status() != RecordingEvaluationStatus.TRANSCRIBE_SUCCEEDED
                && evaluation.status() != RecordingEvaluationStatus.EVAL_FAILED) {
            completion.complete(AiTaskStatus.SUCCEEDED, null, null);
            return;
        }
        String evaluateVersion = versionOrDefault(text(parseParams(task.params()), "evaluateVersion"));
        AiCapabilityResult result = invokeCapability(new AiCapabilityRequest(
                "RECORDING_EVALUATION", evaluation.recordingId(), EVALUATE_CAPABILITY, evaluateVersion,
                evaluation.transcriptVersion(), evaluation.transcriptText()));
        if (!completion.complete(AiTaskStatus.SUCCEEDED, null, null)) {
            return;
        }
        LocalDateTime now = now();
        int attemptNo = nextAttemptNo(repository.findAttempts(id));
        AiAttemptStatus attemptStatus = result.success() ? AiAttemptStatus.SUCCEEDED : AiAttemptStatus.FAILED;
        repository.saveAttempt(new RecordingEvaluationAttempt(
                null, id, attemptNo, attemptStatus, result.simulated(),
                result.success() ? result.output() : null,
                result.success() ? null : failureText(result), now));
        if (result.success()) {
            repository.update(evaluation.withEvaluationSuccess(
                    result.output(), evaluateVersion, result.simulated(), now));
        } else {
            repository.update(evaluation.withEvaluationFailure(
                    failureText(result), evaluateVersion, result.simulated(), now));
        }
    }

    private void failTranscribeTask(AiTask task, String errorCode, String errorMessage) {
        long id = Long.parseLong(task.bizRef());
        repository.findById(id).ifPresent(evaluation -> {
            if (evaluation.status() == RecordingEvaluationStatus.TRANSCRIBING) {
                repository.update(evaluation.withTranscriptFailure(errorText(errorCode, errorMessage),
                        evaluation.transcriptVersion(), evaluation.simulated(), now()));
            }
        });
    }

    private void failEvaluateTask(AiTask task, String errorCode, String errorMessage) {
        long id = Long.parseLong(task.bizRef());
        repository.findById(id).ifPresent(evaluation -> {
            if (evaluation.status() == RecordingEvaluationStatus.TRANSCRIBE_SUCCEEDED) {
                repository.update(evaluation.withEvaluationFailure(errorText(errorCode, errorMessage),
                        evaluation.evaluationVersion(), evaluation.simulated(), now()));
            }
        });
    }

    private RecordingEvaluationView detailOf(RecordingEvaluation evaluation, String taskId) {
        List<RecordingEvaluationAttemptView> attempts = repository.findAttempts(evaluation.id()).stream()
                .map(RecordingEvaluationAttemptView::from)
                .toList();
        return RecordingEvaluationView.from(evaluation, attempts, taskId);
    }

    private String latestTaskId(long evaluationId) {
        return taskService.latestTask(AiTaskType.RECORDING_TRANSCRIBE, AiTaskType.RECORDING_EVALUATION,
                String.valueOf(evaluationId)).map(AiTaskView::id).orElse(null);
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

    private static String params(String transcriptVersion, String evaluateVersion) {
        Map<String, String> map = new LinkedHashMap<>();
        if (transcriptVersion != null) {
            map.put("transcriptVersion", transcriptVersion);
        }
        if (evaluateVersion != null) {
            map.put("evaluateVersion", evaluateVersion);
        }
        return JSON.writeValueAsString(map);
    }

    private static JsonNode parseParams(String params) {
        if (params == null || params.isBlank()) {
            return null;
        }
        try {
            return JSON.readTree(params);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return null;
        }
        return node.get(field).asString();
    }

    private static int nextAttemptNo(List<RecordingEvaluationAttempt> attempts) {
        return attempts.stream().mapToInt(RecordingEvaluationAttempt::attemptNo).max().orElse(0) + 1;
    }

    private static String failureText(AiCapabilityResult result) {
        return errorText(result.errorCode() == null ? "UNKNOWN_ERROR" : result.errorCode(),
                result.errorMessage() == null ? "能力调用失败" : result.errorMessage());
    }

    private static String errorText(String code, String message) {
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
