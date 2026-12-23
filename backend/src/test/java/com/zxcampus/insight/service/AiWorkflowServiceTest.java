package com.zxcampus.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import java.time.Instant;
import java.time.LocalDateTime;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AiWorkflowServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 23, 17, 0);

    private final InMemoryAiWorkflowRepository workflowRepository = new InMemoryAiWorkflowRepository();
    private final InMemoryAiSkillRepository skillRepository = new InMemoryAiSkillRepository();
    private final StubCapabilityPort capabilityPort = new StubCapabilityPort();
    private final AiWorkflowService service = new AiWorkflowService(
            workflowRepository, skillRepository, capabilityPort,
            Clock.fixed(Instant.parse("2026-12-23T09:00:00Z"), ZoneId.of("Asia/Shanghai")));

    private long testedSkillId;

    @BeforeEach
    void setUp() {
        testedSkillId = skillRepository.saveSkill(new AiSkill(
                null, "AGENT", "教学辅助智能体", "LESSON_PLAN_REVIEW", "教案检查", "检查教案",
                "教案正文", "lessonPlan.reviewResult", NOW, NOW)).id();
        skillRepository.saveVersion(new AiSkillVersion(
                null, testedSkillId, "v1.0", AiSkillStatus.TEST_PASSED, "配置", "测试通过", null,
                "tester-01", NOW, true, NOW, NOW));
    }

    @Test
    void createStepsAndEditResetsVerification() {
        long id = createWorkflow("LESSON_PLAN_FLOW");
        assertThat(service.detail(id).status()).isEqualTo("DRAFT");

        AiWorkflowView saved = service.saveSteps(id, steps("v1.0"));
        assertThat(saved.steps()).hasSize(2);
        assertThat(saved.steps().get(0).stepOrder()).isEqualTo(1);
        assertThat(saved.steps().get(0).inputSource()).isEqualTo("教案正文");
        assertThat(saved.steps().get(0).outputTarget()).isEqualTo("lessonPlan.reviewResult");
        assertThat(saved.steps().get(1).skillCode()).isEqualTo("LESSON_PLAN_REVIEW");

        assertThatThrownBy(() -> service.create(new CreateAiWorkflowRequest("LESSON_PLAN_FLOW", "重复", "用途", null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_WORKFLOW_DUPLICATE"));
        assertThatThrownBy(() -> service.saveSteps(id, steps("v9.9")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("VALIDATION_ERROR"));
    }

    @Test
    void verifyRequiresSingleTestedSkillVersionsAndRecordsChecks() {
        long untestedSkill = skillRepository.saveSkill(new AiSkill(
                null, "AGENT", "教学辅助智能体", "DRAFT_SKILL", "草稿技能", "用途",
                null, null, NOW, NOW)).id();
        skillRepository.saveVersion(new AiSkillVersion(
                null, untestedSkill, "v0.1", AiSkillStatus.DRAFT, null, null, null,
                null, null, false, NOW, NOW));

        long id = createWorkflow("LESSON_PLAN_FLOW");
        service.saveSteps(id, new SaveAiWorkflowStepsRequest(List.of(
                new SaveAiWorkflowStepsRequest.Step(1, "DRAFT_SKILL", "v0.1", "教案正文", "review.result"))));
        AiWorkflowVerifyView failedVerify = service.verify(id, new WorkflowOperatorRequest("tester-01"));
        assertThat(failedVerify.workflow().status()).isEqualTo("VERIFY_FAILED");
        assertThat(failedVerify.workflow().verifyMessage()).contains("步骤 1").contains("未通过单项测试");
        assertThat(failedVerify.checks()).hasSize(1);
        assertThat(failedVerify.checks().get(0).success()).isFalse();

        service.saveSteps(id, steps("v1.0"));
        AiWorkflowVerifyView passed = service.verify(id, new WorkflowOperatorRequest("tester-01"));
        assertThat(passed.workflow().status()).isEqualTo("VERIFIED");
        assertThat(passed.workflow().verifiedBy()).isEqualTo("tester-01");
        assertThat(passed.checks()).hasSize(2).allMatch(AiWorkflowVerifyView.StepCheck::success);
        assertThat(passed.checks().get(0).inputSource()).isEqualTo("教案正文");
        assertThat(passed.checks().get(0).outputTarget()).isEqualTo("lessonPlan.reviewResult");
        assertThat(passed.checks().get(0).simulated()).isTrue();
    }

    @Test
    void verifyFailureKeepsReason() {
        long id = createWorkflow("LESSON_PLAN_FLOW");
        service.saveSteps(id, steps("v1.0"));
        capabilityPort.enqueue(AiCapabilityResult.failed(true, "TIMEOUT", "模拟：模型响应超时"));

        AiWorkflowVerifyView result = service.verify(id, new WorkflowOperatorRequest("tester-01"));

        assertThat(result.workflow().status()).isEqualTo("VERIFY_FAILED");
        assertThat(result.workflow().verifyMessage()).contains("TIMEOUT");
        assertThat(result.checks().get(0).success()).isFalse();
    }

    @Test
    void publishRequiresSeparateOperatorAndOpensSkillVersions() {
        long id = createWorkflow("LESSON_PLAN_FLOW");
        service.saveSteps(id, steps("v1.0"));

        assertThatThrownBy(() -> service.publish(id, new WorkflowOperatorRequest("publisher-01")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_WORKFLOW_NOT_VERIFIED"));

        service.verify(id, new WorkflowOperatorRequest("tester-01"));
        assertThatThrownBy(() -> service.publish(id, new WorkflowOperatorRequest("tester-01")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode())
                        .isEqualTo("AI_WORKFLOW_PERMISSION_SEPARATION"));

        AiWorkflowView published = service.publish(id, new WorkflowOperatorRequest("publisher-01"));
        assertThat(published.status()).isEqualTo("PUBLISHED");
        assertThat(published.publishedBy()).isEqualTo("publisher-01");
        assertThat(skillRepository.findVersion(testedSkillId, "v1.0").orElseThrow().status())
                .isEqualTo(AiSkillStatus.PUBLISHED);

        AiWorkflowRunView run = service.invoke(id, new InvokeAiWorkflowRequest("plan-01", null));
        assertThat(run.success()).isTrue();
        assertThat(run.steps()).hasSize(2).allMatch(AiWorkflowRunView.StepRun::success);
        assertThat(run.steps().get(0).simulated()).isTrue();
    }

    @Test
    void disableStopsNewInvocationsAndClosesSkillVersions() {
        long id = createWorkflow("LESSON_PLAN_FLOW");
        service.saveSteps(id, steps("v1.0"));
        service.verify(id, new WorkflowOperatorRequest("tester-01"));
        service.publish(id, new WorkflowOperatorRequest("publisher-01"));

        AiWorkflowView disabled = service.disable(id, new WorkflowOperatorRequest("publisher-01"));
        assertThat(disabled.status()).isEqualTo("DISABLED");
        assertThat(disabled.disabledBy()).isEqualTo("publisher-01");
        assertThat(skillRepository.findVersion(testedSkillId, "v1.0").orElseThrow().status())
                .isEqualTo(AiSkillStatus.DISABLED);

        assertThatThrownBy(() -> service.invoke(id, new InvokeAiWorkflowRequest("plan-01", null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_WORKFLOW_NOT_OPEN"));
    }

    @Test
    void editingPublishedWorkflowIsRejected() {
        long id = createWorkflow("LESSON_PLAN_FLOW");
        service.saveSteps(id, steps("v1.0"));
        service.verify(id, new WorkflowOperatorRequest("tester-01"));
        service.publish(id, new WorkflowOperatorRequest("publisher-01"));

        assertThatThrownBy(() -> service.saveSteps(id, steps("v1.0")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_WORKFLOW_FROZEN"));
    }

    private long createWorkflow(String code) {
        return service.create(new CreateAiWorkflowRequest(code, "备课检查编排", "教案检查后给出修改建议", "备课")).id();
    }

    private static SaveAiWorkflowStepsRequest steps(String version) {
        return new SaveAiWorkflowStepsRequest(List.of(
                new SaveAiWorkflowStepsRequest.Step(1, "LESSON_PLAN_REVIEW", version, "教案正文", "lessonPlan.reviewResult"),
                new SaveAiWorkflowStepsRequest.Step(2, "LESSON_PLAN_REVIEW", version, "教案正文与上一步结果", "lessonPlan.suggestion")));
    }

    private static final class StubCapabilityPort implements AiCapabilityPort {

        private final Deque<AiCapabilityResult> queued = new ArrayDeque<>();

        void enqueue(AiCapabilityResult result) {
            queued.add(result);
        }

        @Override
        public boolean simulated() {
            return true;
        }

        @Override
        public AiCapabilityResult invoke(AiCapabilityRequest request) {
            return queued.isEmpty()
                    ? AiCapabilityResult.succeeded(true, "模拟结果：" + request.capabilityCode() + "@" + request.capabilityVersion())
                    : queued.poll();
        }
    }

    private static final class InMemoryAiWorkflowRepository implements AiWorkflowRepository {

        private final Map<Long, AiWorkflow> workflows = new LinkedHashMap<>();
        private final List<AiWorkflowStep> steps = new ArrayList<>();
        private final AtomicLong workflowSeq = new AtomicLong();
        private final AtomicLong stepSeq = new AtomicLong();

        @Override
        public AiWorkflow saveWorkflow(AiWorkflow workflow) {
            AiWorkflow saved = new AiWorkflow(workflowSeq.incrementAndGet(), workflow.workflowCode(), workflow.name(),
                    workflow.purpose(), workflow.scene(), workflow.status(), workflow.verifiedBy(), workflow.verifiedAt(),
                    workflow.verifyMessage(), workflow.publishedBy(), workflow.publishedAt(), workflow.disabledBy(),
                    workflow.disabledAt(), workflow.createdAt(), workflow.updatedAt());
            workflows.put(saved.id(), saved);
            return saved;
        }

        @Override
        public AiWorkflow updateWorkflow(AiWorkflow workflow) {
            workflows.put(workflow.id(), workflow);
            return workflow;
        }

        @Override
        public Optional<AiWorkflow> findWorkflowById(long id) {
            return Optional.ofNullable(workflows.get(id));
        }

        @Override
        public Optional<AiWorkflow> findWorkflowByCode(String workflowCode) {
            return workflows.values().stream().filter(item -> item.workflowCode().equals(workflowCode)).findFirst();
        }

        @Override
        public List<AiWorkflow> findAllWorkflows() {
            return new ArrayList<>(workflows.values());
        }

        @Override
        public AiWorkflowStep saveStep(AiWorkflowStep step) {
            AiWorkflowStep saved = new AiWorkflowStep(stepSeq.incrementAndGet(), step.workflowId(), step.stepOrder(),
                    step.skillCode(), step.skillVersion(), step.inputSource(), step.outputTarget(), step.createdAt());
            steps.add(saved);
            return saved;
        }

        @Override
        public void deleteSteps(long workflowId) {
            steps.removeIf(item -> item.workflowId() == workflowId);
        }

        @Override
        public List<AiWorkflowStep> findSteps(long workflowId) {
            return steps.stream()
                    .filter(item -> item.workflowId() == workflowId)
                    .sorted(Comparator.comparingInt(AiWorkflowStep::stepOrder))
                    .toList();
        }
    }

    private static final class InMemoryAiSkillRepository implements AiSkillRepository {

        private final Map<Long, AiSkill> skills = new LinkedHashMap<>();
        private final Map<Long, AiSkillVersion> versions = new LinkedHashMap<>();
        private final AtomicLong skillSeq = new AtomicLong();
        private final AtomicLong versionSeq = new AtomicLong();

        @Override
        public AiSkill saveSkill(AiSkill skill) {
            AiSkill saved = new AiSkill(skillSeq.incrementAndGet(), skill.agentCode(), skill.agentName(),
                    skill.skillCode(), skill.name(), skill.purpose(), skill.allowedMaterials(), skill.returnTarget(),
                    skill.createdAt(), skill.updatedAt());
            skills.put(saved.id(), saved);
            return saved;
        }

        @Override
        public Optional<AiSkill> findSkillById(long id) {
            return Optional.ofNullable(skills.get(id));
        }

        @Override
        public Optional<AiSkill> findSkillByCode(String skillCode) {
            return skills.values().stream().filter(item -> item.skillCode().equals(skillCode)).findFirst();
        }

        @Override
        public List<AiSkill> findAllSkills() {
            return new ArrayList<>(skills.values());
        }

        @Override
        public AiSkillVersion saveVersion(AiSkillVersion version) {
            AiSkillVersion saved = new AiSkillVersion(versionSeq.incrementAndGet(), version.skillId(),
                    version.version(), version.status(), version.configText(), version.testOutput(),
                    version.testFailureReason(), version.testedBy(), version.testedAt(), version.simulated(),
                    version.createdAt(), version.updatedAt());
            versions.put(saved.id(), saved);
            return saved;
        }

        @Override
        public AiSkillVersion updateVersion(AiSkillVersion version) {
            versions.put(version.id(), version);
            return version;
        }

        @Override
        public Optional<AiSkillVersion> findVersion(long skillId, String version) {
            return versions.values().stream()
                    .filter(item -> item.skillId() == skillId && item.version().equals(version))
                    .findFirst();
        }

        @Override
        public List<AiSkillVersion> findVersions(long skillId) {
            return versions.values().stream().filter(item -> item.skillId() == skillId).toList();
        }
    }
}
