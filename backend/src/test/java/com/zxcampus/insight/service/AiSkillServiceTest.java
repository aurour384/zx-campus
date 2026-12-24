package com.zxcampus.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.AiSkillVersionView;
import com.zxcampus.insight.dto.AiSkillView;
import com.zxcampus.insight.dto.CreateAiSkillRequest;
import com.zxcampus.insight.dto.CreateAiSkillVersionRequest;
import com.zxcampus.insight.dto.TestAiSkillVersionRequest;
import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import com.zxcampus.insight.port.AiSkill;
import com.zxcampus.insight.port.AiSkillRepository;
import com.zxcampus.insight.port.AiSkillStatus;
import com.zxcampus.insight.port.AiSkillVersion;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AiSkillServiceTest {

    private final InMemoryAiSkillRepository repository = new InMemoryAiSkillRepository();
    private final StubCapabilityPort capabilityPort = new StubCapabilityPort();
    private final AiSkillService service = new AiSkillService(
            repository, capabilityPort, Clock.fixed(Instant.parse("2026-12-23T09:00:00Z"), ZoneId.of("Asia/Shanghai")));

    @Test
    void catalogFieldsAreSavedAndDuplicateCodeRejected() {
        AiSkillView created = service.createSkill(skillRequest("LESSON_PLAN_REVIEW"));
        assertThat(created.skillCode()).isEqualTo("LESSON_PLAN_REVIEW");
        assertThat(created.purpose()).isEqualTo("检查教案是否符合教学要求");
        assertThat(created.allowedMaterials()).isEqualTo("教案正文、课程目录");
        assertThat(created.returnTarget()).isEqualTo("lessonPlan.reviewResult");
        assertThat(created.publishedVersion()).isNull();

        assertThatThrownBy(() -> service.createSkill(skillRequest("LESSON_PLAN_REVIEW")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_SKILL_DUPLICATE"));
        assertThat(service.listSkills()).hasSize(1);
    }

    @Test
    void newVersionStartsAsDraftAndSingleTestPasses() {
        long skillId = service.createSkill(skillRequest("LESSON_PLAN_REVIEW")).id();
        service.createVersion(skillId, new CreateAiSkillVersionRequest("v1.0", "提示词草稿"));
        assertThat(service.detail(skillId).versions().get(0).status()).isEqualTo("DRAFT");

        capabilityPort.enqueue(AiCapabilityResult.succeeded(true, "模拟结果：单项测试通过"));
        AiSkillVersionView tested = service.testVersion(skillId, "v1.0", new TestAiSkillVersionRequest("tester-01"));

        assertThat(tested.status()).isEqualTo("TEST_PASSED");
        assertThat(tested.testOutput()).isEqualTo("模拟结果：单项测试通过");
        assertThat(tested.testFailureReason()).isNull();
        assertThat(tested.testedBy()).isEqualTo("tester-01");
        assertThat(tested.simulated()).isTrue();
    }

    @Test
    void failedSingleTestKeepsReasonAndDoesNotReplacePublishedVersion() {
        long skillId = service.createSkill(skillRequest("LESSON_PLAN_REVIEW")).id();
        LocalDateTime now = LocalDateTime.of(2026, 12, 23, 10, 0);
        repository.saveVersion(new AiSkillVersion(
                null, skillId, "v1.0", AiSkillStatus.PUBLISHED, "已发布配置", "旧结果", null,
                "tester-00", now, true, now, now));
        service.createVersion(skillId, new CreateAiSkillVersionRequest("v1.1", "新配置"));

        capabilityPort.enqueue(AiCapabilityResult.failed(true, "SAMPLE_CAPABILITY_FAILURE", "模拟：能力服务暂时不可用"));
        AiSkillVersionView tested = service.testVersion(skillId, "v1.1", new TestAiSkillVersionRequest("tester-01"));

        assertThat(tested.status()).isEqualTo("TEST_FAILED");
        assertThat(tested.testFailureReason()).contains("SAMPLE_CAPABILITY_FAILURE").contains("能力服务暂时不可用");
        assertThat(tested.testOutput()).isNull();

        AiSkillView detail = service.detail(skillId);
        assertThat(detail.publishedVersion()).isEqualTo("v1.0");
        AiSkillVersionView published = detail.versions().stream()
                .filter(item -> item.version().equals("v1.0")).findFirst().orElseThrow();
        assertThat(published.status()).isEqualTo("PUBLISHED");
        assertThat(published.testOutput()).isEqualTo("旧结果");
    }

    @Test
    void publishedVersionCannotBeRetested() {
        long skillId = service.createSkill(skillRequest("LESSON_PLAN_REVIEW")).id();
        LocalDateTime now = LocalDateTime.of(2026, 12, 23, 10, 0);
        repository.saveVersion(new AiSkillVersion(
                null, skillId, "v1.0", AiSkillStatus.PUBLISHED, "已发布配置", "旧结果", null,
                "tester-00", now, true, now, now));

        assertThatThrownBy(() -> service.testVersion(skillId, "v1.0", new TestAiSkillVersionRequest("tester-01")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_SKILL_VERSION_FROZEN"));
    }

    @Test
    void duplicateVersionAndMissingTargetsAreRejected() {
        long skillId = service.createSkill(skillRequest("LESSON_PLAN_REVIEW")).id();
        service.createVersion(skillId, new CreateAiSkillVersionRequest("v1.0", null));

        assertThatThrownBy(() -> service.createVersion(skillId, new CreateAiSkillVersionRequest("v1.0", null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_SKILL_VERSION_DUPLICATE"));
        assertThatThrownBy(() -> service.detail(999L))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("AI_SKILL_NOT_FOUND");
                });
        assertThatThrownBy(() -> service.testVersion(skillId, "v9.9", new TestAiSkillVersionRequest("tester-01")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_SKILL_VERSION_NOT_FOUND"));
    }

    private static CreateAiSkillRequest skillRequest(String skillCode) {
        return new CreateAiSkillRequest(
                "ACHIEVEMENT_AGENT", "成绩分析智能体", skillCode, "教案检查",
                "检查教案是否符合教学要求", "教案正文、课程目录", "lessonPlan.reviewResult");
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
            return queued.isEmpty() ? AiCapabilityResult.succeeded(true, "模拟结果：默认成功") : queued.poll();
        }
    }

    private static final class InMemoryAiSkillRepository implements AiSkillRepository {

        private final Map<Long, AiSkill> skills = new LinkedHashMap<>();
        private final Map<Long, AiSkillVersion> versions = new LinkedHashMap<>();
        private long skillSeq = 0;
        private long versionSeq = 0;

        @Override
        public AiSkill saveSkill(AiSkill skill) {
            AiSkill saved = new AiSkill(++skillSeq, skill.agentCode(), skill.agentName(), skill.skillCode(),
                    skill.name(), skill.purpose(), skill.allowedMaterials(), skill.returnTarget(),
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
            AiSkillVersion saved = new AiSkillVersion(++versionSeq, version.skillId(), version.version(),
                    version.status(), version.configText(), version.testOutput(), version.testFailureReason(),
                    version.testedBy(), version.testedAt(), version.simulated(), version.createdAt(), version.updatedAt());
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
