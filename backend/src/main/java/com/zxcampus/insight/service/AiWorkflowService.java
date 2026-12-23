package com.zxcampus.insight.service;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.AiWorkflowRunView;
import com.zxcampus.insight.dto.AiWorkflowVerifyView;
import com.zxcampus.insight.dto.AiWorkflowView;
import com.zxcampus.insight.dto.CreateAiWorkflowRequest;
import com.zxcampus.insight.dto.InvokeAiWorkflowRequest;
import com.zxcampus.insight.dto.SaveAiWorkflowStepsRequest;
import com.zxcampus.insight.dto.WorkflowOperatorRequest;
import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import com.zxcampus.insight.port.AiSkill;
import com.zxcampus.insight.port.AiSkillRepository;
import com.zxcampus.insight.port.AiSkillStatus;
import com.zxcampus.insight.port.AiSkillVersion;
import com.zxcampus.insight.port.AiWorkflow;
import com.zxcampus.insight.port.AiWorkflowRepository;
import com.zxcampus.insight.port.AiWorkflowStatus;
import com.zxcampus.insight.port.AiWorkflowStep;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiWorkflowService {

    private static final ZoneId CST = ZoneId.of("Asia/Shanghai");

    private final AiWorkflowRepository repository;
    private final AiSkillRepository skillRepository;
    private final AiCapabilityPort capabilityPort;
    private final Clock clock;

    @Autowired
    public AiWorkflowService(AiWorkflowRepository repository, AiSkillRepository skillRepository,
                             AiCapabilityPort capabilityPort) {
        this(repository, skillRepository, capabilityPort, Clock.system(CST));
    }

    AiWorkflowService(AiWorkflowRepository repository, AiSkillRepository skillRepository,
                      AiCapabilityPort capabilityPort, Clock clock) {
        this.repository = repository;
        this.skillRepository = skillRepository;
        this.capabilityPort = capabilityPort;
        this.clock = clock;
    }

    @Transactional
    public AiWorkflowView create(CreateAiWorkflowRequest request) {
        String workflowCode = requireText(request.workflowCode(), "workflowCode");
        String name = requireText(request.name(), "name");
        String purpose = requireText(request.purpose(), "purpose");
        if (repository.findWorkflowByCode(workflowCode).isPresent()) {
            throw ApiException.badRequest("AI_WORKFLOW_DUPLICATE", "编排编码已存在：" + workflowCode);
        }
        AiWorkflow saved = repository.saveWorkflow(
                AiWorkflow.draft(workflowCode, name, purpose, trimToNull(request.scene()), now()));
        return AiWorkflowView.from(saved, List.of());
    }

    @Transactional(readOnly = true)
    public List<AiWorkflowView> list() {
        return repository.findAllWorkflows().stream()
                .map(workflow -> AiWorkflowView.from(workflow, repository.findSteps(workflow.id())))
                .toList();
    }

    @Transactional(readOnly = true)
    public AiWorkflowView detail(long id) {
        AiWorkflow workflow = requireWorkflow(id);
        return AiWorkflowView.from(workflow, repository.findSteps(id));
    }

    @Transactional
    public AiWorkflowView saveSteps(long id, SaveAiWorkflowStepsRequest request) {
        AiWorkflow workflow = requireWorkflow(id);
        if (workflow.status() == AiWorkflowStatus.PUBLISHED || workflow.status() == AiWorkflowStatus.DISABLED) {
            throw ApiException.badRequest("AI_WORKFLOW_FROZEN", "已发布或已停用的编排不能修改步骤，请新建编排");
        }
        if (request == null || request.steps() == null || request.steps().isEmpty()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "至少需要一个编排步骤");
        }
        Set<Integer> orders = new HashSet<>();
        LocalDateTime now = now();
        List<SaveAiWorkflowStepsRequest.Step> steps = new ArrayList<>();
        for (SaveAiWorkflowStepsRequest.Step step : request.steps()) {
            int order = step.stepOrder() == null ? 0 : step.stepOrder();
            if (order < 1 || !orders.add(order)) {
                throw ApiException.badRequest("VALIDATION_ERROR", "步骤顺序须为不重复的正整数：" + order);
            }
            String skillCode = requireText(step.skillCode(), "skillCode");
            String skillVersion = requireText(step.skillVersion(), "skillVersion");
            findSkillVersion(skillCode, skillVersion)
                    .orElseThrow(() -> ApiException.badRequest("VALIDATION_ERROR",
                            "技能版本不存在：" + skillCode + "@" + skillVersion));
            steps.add(new SaveAiWorkflowStepsRequest.Step(order, skillCode, skillVersion,
                    requireText(step.inputSource(), "inputSource"), requireText(step.outputTarget(), "outputTarget")));
        }
        repository.deleteSteps(id);
        steps.stream()
                .sorted((left, right) -> Integer.compare(left.stepOrder(), right.stepOrder()))
                .forEach(step -> repository.saveStep(new AiWorkflowStep(
                        null, id, step.stepOrder(), step.skillCode(), step.skillVersion(),
                        step.inputSource(), step.outputTarget(), now)));
        repository.updateWorkflow(workflow.withStepsReset(now));
        return detail(id);
    }

    @Transactional
    public AiWorkflowVerifyView verify(long id, WorkflowOperatorRequest request) {
        AiWorkflow workflow = requireWorkflow(id);
        String operator = requireText(request.operator(), "operator");
        if (workflow.status() == AiWorkflowStatus.PUBLISHED || workflow.status() == AiWorkflowStatus.DISABLED) {
            throw ApiException.badRequest("AI_WORKFLOW_FROZEN", "已发布或已停用的编排不能重新联调");
        }
        List<AiWorkflowStep> steps = repository.findSteps(id);
        if (steps.isEmpty()) {
            throw ApiException.badRequest("AI_WORKFLOW_NO_STEPS", "请先配置编排步骤再联调");
        }
        List<AiWorkflowVerifyView.StepCheck> checks = new ArrayList<>();
        String firstFailure = null;
        for (AiWorkflowStep step : steps) {
            AiWorkflowVerifyView.StepCheck check = checkStep(workflow, step);
            checks.add(check);
            if (!check.success() && firstFailure == null) {
                firstFailure = "步骤 " + step.stepOrder() + "（" + step.skillCode() + "@" + step.skillVersion()
                        + "）：" + check.errorMessage();
            }
        }
        boolean success = firstFailure == null;
        AiWorkflow updated = repository.updateWorkflow(
                workflow.withVerified(success, success ? null : truncate(firstFailure, 1024), operator, now()));
        return new AiWorkflowVerifyView(AiWorkflowView.from(updated, steps), checks);
    }

    @Transactional
    public AiWorkflowView publish(long id, WorkflowOperatorRequest request) {
        AiWorkflow workflow = requireWorkflow(id);
        String operator = requireText(request.operator(), "operator");
        if (workflow.status() == AiWorkflowStatus.PUBLISHED) {
            throw ApiException.badRequest("AI_WORKFLOW_ALREADY_PUBLISHED", "该编排已发布");
        }
        if (workflow.status() == AiWorkflowStatus.DISABLED) {
            throw ApiException.badRequest("AI_WORKFLOW_FROZEN", "已停用的编排不能发布");
        }
        if (workflow.status() != AiWorkflowStatus.VERIFIED) {
            throw ApiException.badRequest("AI_WORKFLOW_NOT_VERIFIED", "联调通过后才能发布");
        }
        if (operator.equals(workflow.verifiedBy())) {
            throw ApiException.badRequest("AI_WORKFLOW_PERMISSION_SEPARATION",
                    "测试权与发布权独立，发布人不能与联调测试人相同");
        }
        List<AiWorkflowStep> steps = repository.findSteps(id);
        LocalDateTime now = now();
        for (AiWorkflowStep step : steps) {
            AiSkillVersion version = findSkillVersion(step.skillCode(), step.skillVersion())
                    .orElseThrow(() -> ApiException.badRequest("AI_WORKFLOW_SKILL_MISSING",
                            "技能版本不存在：" + step.skillCode() + "@" + step.skillVersion()));
            if (version.status() == AiSkillStatus.TEST_PASSED) {
                skillRepository.updateVersion(version.withStatus(AiSkillStatus.PUBLISHED, now));
            } else if (version.status() != AiSkillStatus.PUBLISHED) {
                throw ApiException.badRequest("AI_WORKFLOW_NOT_VERIFIED",
                        "技能版本未通过单项测试：" + step.skillCode() + "@" + step.skillVersion());
            }
        }
        AiWorkflow updated = repository.updateWorkflow(workflow.withPublished(operator, now));
        return AiWorkflowView.from(updated, steps);
    }

    @Transactional
    public AiWorkflowView disable(long id, WorkflowOperatorRequest request) {
        AiWorkflow workflow = requireWorkflow(id);
        String operator = requireText(request.operator(), "operator");
        if (workflow.status() == AiWorkflowStatus.DISABLED) {
            throw ApiException.badRequest("AI_WORKFLOW_ALREADY_DISABLED", "该编排已停用");
        }
        if (workflow.status() != AiWorkflowStatus.PUBLISHED && workflow.status() != AiWorkflowStatus.VERIFIED) {
            throw ApiException.badRequest("AI_WORKFLOW_NOT_DISABLEABLE", "仅已发布或已联调通过的编排可以停用");
        }
        List<AiWorkflowStep> steps = repository.findSteps(id);
        LocalDateTime now = now();
        Set<String> usedByOtherPublished = new HashSet<>();
        for (AiWorkflow other : repository.findAllWorkflows()) {
            if (other.id() != null && other.id() == id) {
                continue;
            }
            if (other.status() == AiWorkflowStatus.PUBLISHED) {
                for (AiWorkflowStep step : repository.findSteps(other.id())) {
                    usedByOtherPublished.add(step.skillCode() + "@" + step.skillVersion());
                }
            }
        }
        for (AiWorkflowStep step : steps) {
            String key = step.skillCode() + "@" + step.skillVersion();
            if (usedByOtherPublished.contains(key)) {
                continue;
            }
            findSkillVersion(step.skillCode(), step.skillVersion())
                    .filter(version -> version.status() == AiSkillStatus.PUBLISHED)
                    .ifPresent(version -> skillRepository.updateVersion(
                            version.withStatus(AiSkillStatus.DISABLED, now)));
        }
        AiWorkflow updated = repository.updateWorkflow(workflow.withDisabled(operator, now));
        return AiWorkflowView.from(updated, steps);
    }

    @Transactional(readOnly = true)
    public AiWorkflowRunView invoke(long id, InvokeAiWorkflowRequest request) {
        AiWorkflow workflow = requireWorkflow(id);
        if (workflow.status() != AiWorkflowStatus.PUBLISHED) {
            throw ApiException.badRequest("AI_WORKFLOW_NOT_OPEN", "编排未发布或已停用，不能接收新调用");
        }
        String bizId = requireText(request.bizId(), "bizId");
        List<AiWorkflowStep> steps = repository.findSteps(id);
        if (steps.isEmpty()) {
            throw ApiException.badRequest("AI_WORKFLOW_NO_STEPS", "编排没有步骤，无法调用");
        }
        List<AiWorkflowRunView.StepRun> runs = new ArrayList<>();
        boolean allSuccess = true;
        for (AiWorkflowStep step : steps) {
            Optional<AiSkillVersion> version = findSkillVersion(step.skillCode(), step.skillVersion());
            if (version.isEmpty() || version.get().status() != AiSkillStatus.PUBLISHED) {
                allSuccess = false;
                String reason = version.isEmpty() ? "技能版本不存在"
                        : "技能版本未开放（当前 " + version.get().status().name() + "）";
                runs.add(new AiWorkflowRunView.StepRun(
                        step.stepOrder(), step.skillCode(), step.skillVersion(), step.outputTarget(),
                        false, null, "AI_SKILL_NOT_OPEN", reason, version.map(AiSkillVersion::simulated).orElse(false)));
                continue;
            }
            AiCapabilityResult result = invokeCapability(new AiCapabilityRequest(
                    "WORKFLOW_RUN", bizId, step.skillCode(), step.skillVersion(), step.inputSource(),
                    request.inputPayload()));
            if (!result.success()) {
                allSuccess = false;
            }
            runs.add(new AiWorkflowRunView.StepRun(
                    step.stepOrder(), step.skillCode(), step.skillVersion(), step.outputTarget(),
                    result.success(), result.output(), result.errorCode(), result.errorMessage(), result.simulated()));
        }
        return new AiWorkflowRunView(workflow.id(), workflow.workflowCode(), allSuccess, runs);
    }

    private AiWorkflowVerifyView.StepCheck checkStep(AiWorkflow workflow, AiWorkflowStep step) {
        Optional<AiSkillVersion> version = findSkillVersion(step.skillCode(), step.skillVersion());
        if (version.isEmpty()) {
            return new AiWorkflowVerifyView.StepCheck(
                    step.stepOrder(), step.skillCode(), step.skillVersion(), step.inputSource(),
                    step.outputTarget(), false, null, "技能或版本不存在", false);
        }
        AiSkillVersion target = version.get();
        if (target.status() != AiSkillStatus.TEST_PASSED && target.status() != AiSkillStatus.PUBLISHED) {
            return new AiWorkflowVerifyView.StepCheck(
                    step.stepOrder(), step.skillCode(), step.skillVersion(), step.inputSource(),
                    step.outputTarget(), false, null,
                    "技能版本未通过单项测试（当前 " + target.status().name() + "）", target.simulated());
        }
        AiCapabilityResult result = invokeCapability(new AiCapabilityRequest(
                "WORKFLOW_VERIFY", workflow.workflowCode() + "#step-" + step.stepOrder(),
                step.skillCode(), step.skillVersion(), step.inputSource(), "workflow-verify"));
        String errorMessage = result.success() ? null : failureText(result);
        return new AiWorkflowVerifyView.StepCheck(
                step.stepOrder(), step.skillCode(), step.skillVersion(), step.inputSource(),
                step.outputTarget(), result.success(), result.success() ? result.output() : null,
                errorMessage, result.simulated());
    }

    private Optional<AiSkillVersion> findSkillVersion(String skillCode, String skillVersion) {
        Optional<AiSkill> skill = skillRepository.findSkillByCode(skillCode);
        if (skill.isEmpty()) {
            return Optional.empty();
        }
        return skillRepository.findVersion(skill.get().id(), skillVersion);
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

    private static String failureText(AiCapabilityResult result) {
        String code = result.errorCode() == null ? "UNKNOWN_ERROR" : result.errorCode();
        String message = result.errorMessage() == null ? "能力调用失败" : result.errorMessage();
        return code + "：" + message;
    }

    private AiWorkflow requireWorkflow(long id) {
        return repository.findWorkflowById(id)
                .orElseThrow(() -> ApiException.notFound("AI_WORKFLOW_NOT_FOUND", "编排不存在"));
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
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

    private static String truncate(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }
}
