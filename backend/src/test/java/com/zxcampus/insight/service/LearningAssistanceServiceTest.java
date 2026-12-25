package com.zxcampus.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.adapter.SampleJobPositionQueryPort;
import com.zxcampus.insight.dto.LearningAssistRequest;
import com.zxcampus.insight.dto.LearningAssistResultView;
import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import com.zxcampus.insight.port.LearningAssistRecord;
import com.zxcampus.insight.port.LearningAssistRepository;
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
import org.springframework.http.HttpStatus;

class LearningAssistanceServiceTest {

    private final InMemoryLearningAssistRepository repository = new InMemoryLearningAssistRepository();
    private final StubCapabilityPort capabilityPort = new StubCapabilityPort();
    private final LearningAssistanceService service = new LearningAssistanceService(
            repository, new SampleJobPositionQueryPort(), capabilityPort,
            Clock.fixed(Instant.parse("2026-12-23T12:00:00Z"), ZoneId.of("Asia/Shanghai")));

    @Test
    void jobMatchUsesPlatformPositionAndSelectedMaterialsOnly() {
        LearningAssistResultView result = service.jobMatch(new LearningAssistRequest(
                "student-01", "student-01", "job-backend-01", null,
                List.of("resume-v1", "project-campus-01"), null));

        assertThat(result.serviceType()).isEqualTo("JOB_MATCH");
        assertThat(result.positionRef()).isEqualTo("job-backend-01");
        assertThat(result.jobRequirement()).contains("Java");
        assertThat(result.selectedMaterials()).containsExactly("resume-v1", "project-campus-01");
        assertThat(result.evidenceBasis()).contains("仅使用本次选定材料").contains("resume-v1").contains("Java 后端开发实习生");
        assertThat(result.evidenceGaps()).isNotBlank();
        assertThat(result.simulated()).isTrue();
        assertThat(result.resultText()).isNotBlank();
        assertThat(capabilityPort.requests).hasSize(1);
        assertThat(capabilityPort.requests.get(0).inputPayload())
                .contains("resume-v1").contains("project-campus-01").contains("Spring Boot");
    }

    @Test
    void jobMatchWithCustomRequirementAndMissingRequirement() {
        LearningAssistResultView result = service.jobMatch(new LearningAssistRequest(
                "student-01", "student-01", null, "熟悉 MySQL 与接口测试",
                List.of("resume-v1"), null));
        assertThat(result.positionRef()).isNull();
        assertThat(result.jobRequirement()).isEqualTo("熟悉 MySQL 与接口测试");
        assertThat(result.evidenceBasis()).contains("resume-v1");

        assertThatThrownBy(() -> service.jobMatch(new LearningAssistRequest(
                "student-01", "student-01", null, " ", List.of("resume-v1"), null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("JOB_REQUIREMENT_MISSING"));
        assertThatThrownBy(() -> service.jobMatch(new LearningAssistRequest(
                "student-01", "student-01", "job-unknown", null, List.of("resume-v1"), null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("JOB_POSITION_NOT_FOUND"));
    }

    @Test
    void resultOnlyReturnedToOwner() {
        assertThatThrownBy(() -> service.qa(new LearningAssistRequest(
                "student-01", "student-02", null, null, List.of("material-01"), "问题")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(api.getCode()).isEqualTo("LEARNING_ASSIST_NOT_OWNER");
                });

        LearningAssistResultView saved = service.resume(new LearningAssistRequest(
                "student-01", "student-01", null, null, List.of("resume-v1"), "完善项目描述"));
        assertThatThrownBy(() -> service.listRecords("student-01", "student-02"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("LEARNING_ASSIST_NOT_OWNER"));
        assertThatThrownBy(() -> service.detailRecord(saved.id(), "student-02"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThat(service.listRecords("student-01", "student-01")).hasSize(1);
        assertThat(service.detailRecord(saved.id(), "student-01").id()).isEqualTo(saved.id());
    }

    @Test
    void atLeastOneSelectedMaterialIsRequired() {
        assertThatThrownBy(() -> service.resume(new LearningAssistRequest(
                "student-01", "student-01", null, null, List.of(), "完善简历")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("VALIDATION_ERROR"));
        assertThatThrownBy(() -> service.resume(new LearningAssistRequest(
                "student-01", "student-01", null, null, List.of("  "), "完善简历")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("VALIDATION_ERROR"));
    }

    @Test
    void qaInterviewAndResumeCanRunIndependently() {
        LearningAssistResultView qa = service.qa(new LearningAssistRequest(
                "student-01", "student-01", null, null, List.of("course-01"), "为什么使用索引？"));
        assertThat(qa.serviceType()).isEqualTo("QA");
        assertThat(qa.resultText()).isNotBlank();

        assertThatThrownBy(() -> service.qa(new LearningAssistRequest(
                "student-01", "student-01", null, null, List.of("course-01"), " ")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("VALIDATION_ERROR"));

        LearningAssistResultView interview = service.interview(new LearningAssistRequest(
                "student-01", "student-01", null, "熟悉 Vue 3 与 TypeScript", List.of("resume-v1"), null));
        assertThat(interview.serviceType()).isEqualTo("INTERVIEW");
        assertThat(interview.resultText()).isNotBlank();

        LearningAssistResultView resume = service.resume(new LearningAssistRequest(
                "student-01", "student-01", null, null, List.of("resume-v1", "resume-v1"), "补充项目经历"));
        assertThat(resume.serviceType()).isEqualTo("RESUME");
        assertThat(resume.selectedMaterials()).containsExactly("resume-v1");
        assertThat(capabilityPort.requests).hasSize(3);
        assertThat(capabilityPort.requests.get(0).capabilityCode()).isEqualTo("LEARNING_QA");
        assertThat(capabilityPort.requests.get(1).capabilityCode()).isEqualTo("MOCK_INTERVIEW");
        assertThat(capabilityPort.requests.get(2).capabilityCode()).isEqualTo("RESUME_ASSIST");
    }

    @Test
    void realCapabilityResultDoesNotLabelGapsAsSimulated() {
        capabilityPort.enqueue(AiCapabilityResult.succeeded(false, "真实结果：已按选定材料完成匹配"));

        LearningAssistResultView result = service.jobMatch(new LearningAssistRequest(
                "student-01", "student-01", "job-backend-01", null,
                List.of("course-01"), null));

        assertThat(result.simulated()).isFalse();
        assertThat(result.resultText()).isEqualTo("真实结果：已按选定材料完成匹配");
        assertThat(result.evidenceGaps()).doesNotContain("模拟");
        assertThat(result.evidenceGaps()).contains("岗位要求相关").contains("不引用同学作品或整班录屏");
    }

    @Test
    void capabilityFailureReturnsBadGatewayWithoutSavingRecord() {
        capabilityPort.enqueue(AiCapabilityResult.failed(true, "TIMEOUT", "模拟：服务超时"));

        assertThatThrownBy(() -> service.resume(new LearningAssistRequest(
                "student-01", "student-01", null, null, List.of("resume-v1"), null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(api.getCode()).isEqualTo("LEARNING_ASSIST_FAILED");
                });
        assertThat(repository.findByStudent("student-01")).isEmpty();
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
            return queued.isEmpty()
                    ? AiCapabilityResult.succeeded(true, "模拟结果：" + request.capabilityCode() + " 已生成")
                    : queued.poll();
        }
    }

    private static final class InMemoryLearningAssistRepository implements LearningAssistRepository {

        private final Map<Long, LearningAssistRecord> records = new LinkedHashMap<>();
        private final AtomicLong seq = new AtomicLong();

        @Override
        public LearningAssistRecord save(LearningAssistRecord record) {
            LearningAssistRecord saved = new LearningAssistRecord(seq.incrementAndGet(), record.studentId(),
                    record.viewerId(), record.serviceType(), record.positionRef(), record.jobRequirement(),
                    record.selectedMaterials(), record.inputText(), record.resultText(), record.evidenceBasis(),
                    record.evidenceGaps(), record.simulated(), record.createdAt());
            records.put(saved.id(), saved);
            return saved;
        }

        @Override
        public Optional<LearningAssistRecord> findById(long id) {
            return Optional.ofNullable(records.get(id));
        }

        @Override
        public List<LearningAssistRecord> findByStudent(String studentId) {
            return records.values().stream()
                    .filter(item -> item.studentId().equals(studentId))
                    .sorted(Comparator.comparing(LearningAssistRecord::id).reversed())
                    .toList();
        }
    }
}
