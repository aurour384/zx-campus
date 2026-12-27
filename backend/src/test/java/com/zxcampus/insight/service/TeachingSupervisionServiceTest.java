package com.zxcampus.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.CreateTeachingIssueRequest;
import com.zxcampus.insight.dto.ReviewTeachingIssueRequest;
import com.zxcampus.insight.dto.SubmitTeachingEvidenceRequest;
import com.zxcampus.insight.dto.TeachingIssueView;
import com.zxcampus.insight.port.TeachingEvidence;
import com.zxcampus.insight.port.TeachingIssue;
import com.zxcampus.insight.port.TeachingIssueRepository;
import com.zxcampus.insight.port.TeachingIssueStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class TeachingSupervisionServiceTest {

    private final InMemoryTeachingIssueRepository repository = new InMemoryTeachingIssueRepository();
    private final TeachingSupervisionService service = new TeachingSupervisionService(
            repository, Clock.fixed(Instant.parse("2026-12-23T11:00:00Z"), ZoneId.of("Asia/Shanghai")));

    @Test
    void createIssueLinksOriginalRecordAndAssignsTeacher() {
        TeachingIssueView created = service.create(createRequest("teacher-01"));

        assertThat(created.status()).isEqualTo("ASSIGNED");
        assertThat(created.scopeType()).isEqualTo("CLASS");
        assertThat(created.scopeRef()).isEqualTo("class-01");
        assertThat(created.recordType()).isEqualTo("LESSON_PLAN");
        assertThat(created.recordRef()).isEqualTo("lesson-plan-2026-12-23");
        assertThat(created.teacherId()).isEqualTo("teacher-01");
        assertThat(created.requirement()).isEqualTo("补充课堂提问环节的设计说明");
        assertThat(created.createdBy()).isEqualTo("supervisor-01");
        assertThat(created.evidences()).isEmpty();

        assertThatThrownBy(() -> service.create(new CreateTeachingIssueRequest(
                "CLASS", " ", "标题", null, "LESSON_PLAN", "ref", "teacher-01", "要求", "supervisor-01")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("VALIDATION_ERROR"));
    }

    @Test
    void createAcceptsJiaReferenceDictionaryAndNormalizesCase() {
        TeachingIssueView created = service.create(new CreateTeachingIssueRequest(
                "course_version", "4001", "课题缺少确认版教案", "备课包已确认但未附教案",
                "lesson_prep", "BP-20261225-001", "2001", "补充确认版教案并重新送审", "1"));

        assertThat(created.scopeType()).isEqualTo("COURSE_VERSION");
        assertThat(created.scopeRef()).isEqualTo("4001");
        assertThat(created.recordType()).isEqualTo("LESSON_PREP");
        assertThat(created.recordRef()).isEqualTo("BP-20261225-001");
    }

    @Test
    void createRejectsUnknownReferenceTypes() {
        assertThatThrownBy(() -> service.create(new CreateTeachingIssueRequest(
                "UNKNOWN_SCOPE", "4001", "标题", null, "LESSON_PREP", "BP-1", "2001", "要求", "1")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(org.springframework.http.HttpStatus.BAD_REQUEST);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("VALIDATION_ERROR");
                    assertThat(ex.getMessage()).contains("scopeType").contains("取值不支持");
                });

        assertThatThrownBy(() -> service.create(new CreateTeachingIssueRequest(
                "CLASS", "1001", "标题", null, "UNKNOWN_RECORD", "ref", "2001", "要求", "1")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getCode()).isEqualTo("VALIDATION_ERROR");
                    assertThat(ex.getMessage()).contains("recordType").contains("取值不支持");
                });
    }

    @Test
    void listScopeTypeFilterNormalizesCase() {
        service.create(createRequest("teacher-01"));

        assertThat(service.list("class", null, null, null)).hasSize(1);
        assertThat(service.list("CLASS", null, null, null)).hasSize(1);
        assertThat(service.list("teaching_session", null, null, null)).isEmpty();
    }

    @Test
    void submittingEvidenceDoesNotCloseIssueAutomatically() {
        long id = service.create(createRequest("teacher-01")).id();

        TeachingIssueView afterSubmit = service.submitEvidence(id, new SubmitTeachingEvidenceRequest(
                "REVISED_LESSON_PLAN", "lesson-plan-v2", "已补充提问环节", "teacher-01"));

        assertThat(afterSubmit.status()).isEqualTo("EVIDENCE_SUBMITTED");
        assertThat(afterSubmit.closedAt()).isNull();
        assertThat(afterSubmit.evidences()).hasSize(1);
        assertThat(afterSubmit.evidences().get(0).outcome()).isEqualTo("PENDING");
        assertThat(afterSubmit.evidences().get(0).evidenceRef()).isEqualTo("lesson-plan-v2");
    }

    @Test
    void reviewCloseRequiresSubmittedEvidenceAndRecordsOutcome() {
        long id = service.create(createRequest("teacher-01")).id();

        assertThatThrownBy(() -> service.review(id, new ReviewTeachingIssueRequest(
                "supervisor-01", "CLOSE", "核对通过")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("TEACHING_ISSUE_NO_EVIDENCE"));

        service.submitEvidence(id, new SubmitTeachingEvidenceRequest(
                "REVISED_LESSON_PLAN", "lesson-plan-v2", "已补充提问环节", "teacher-01"));
        TeachingIssueView closed = service.review(id, new ReviewTeachingIssueRequest(
                "supervisor-01", "CLOSE", "核对通过"));

        assertThat(closed.status()).isEqualTo("CLOSED");
        assertThat(closed.closeType()).isEqualTo("IMPROVED");
        assertThat(closed.closedBy()).isEqualTo("supervisor-01");
        assertThat(closed.closeNote()).isEqualTo("核对通过");
        assertThat(closed.evidences()).hasSize(1);
        assertThat(closed.evidences().get(0).outcome()).isEqualTo("ACCEPTED");

        assertThatThrownBy(() -> service.submitEvidence(id, new SubmitTeachingEvidenceRequest(
                "TUTORING_NOTE", "note-2", null, "teacher-01")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("TEACHING_ISSUE_CLOSED"));
    }

    @Test
    void continueFollowUpKeepsPreviousEvidenceAndRequiresReason() {
        long id = service.create(createRequest("teacher-01")).id();
        service.submitEvidence(id, new SubmitTeachingEvidenceRequest(
                "REVISED_LESSON_PLAN", "lesson-plan-v2", "第一次修订", "teacher-01"));

        assertThatThrownBy(() -> service.review(id, new ReviewTeachingIssueRequest(
                "supervisor-01", "CONTINUE_FOLLOW_UP", " ")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("VALIDATION_ERROR"));

        TeachingIssueView followedUp = service.review(id, new ReviewTeachingIssueRequest(
                "supervisor-01", "CONTINUE_FOLLOW_UP", "提问环节仍缺少学生反馈"));

        assertThat(followedUp.status()).isEqualTo("ASSIGNED");
        assertThat(followedUp.followUpReason()).isEqualTo("提问环节仍缺少学生反馈");
        assertThat(followedUp.evidences()).hasSize(1);
        assertThat(followedUp.evidences().get(0).outcome()).isEqualTo("NOT_ACCEPTED");
        assertThat(followedUp.evidences().get(0).evidenceRef()).isEqualTo("lesson-plan-v2");

        TeachingIssueView secondSubmit = service.submitEvidence(id, new SubmitTeachingEvidenceRequest(
                "LESSON_RECORD", "record-2026-12-25", "补充后续授课记录", "teacher-01"));
        assertThat(secondSubmit.status()).isEqualTo("EVIDENCE_SUBMITTED");
        assertThat(secondSubmit.evidences()).hasSize(2);
        assertThat(secondSubmit.evidences().get(0).evidenceRef()).isEqualTo("lesson-plan-v2");
        assertThat(secondSubmit.evidences().get(1).outcome()).isEqualTo("PENDING");
    }

    @Test
    void noImprovementCanCloseDirectlyOnlyWhenNoEvidenceSubmitted() {
        long id = service.create(createRequest("teacher-01")).id();
        service.submitEvidence(id, new SubmitTeachingEvidenceRequest(
                "REVISED_LESSON_PLAN", "lesson-plan-v2", null, "teacher-01"));
        assertThatThrownBy(() -> service.review(id, new ReviewTeachingIssueRequest(
                "supervisor-01", "CLOSE_NO_IMPROVEMENT", "无需改进")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("TEACHING_ISSUE_HAS_EVIDENCE"));

        long directId = service.create(createRequest("teacher-02")).id();
        TeachingIssueView closed = service.review(directId, new ReviewTeachingIssueRequest(
                "supervisor-01", "CLOSE_NO_IMPROVEMENT", "查阅后无需改进"));

        assertThat(closed.status()).isEqualTo("CLOSED");
        assertThat(closed.closeType()).isEqualTo("NO_IMPROVEMENT");
        assertThat(closed.closeNote()).isEqualTo("查阅后无需改进");
    }

    @Test
    void listFiltersByScopeTeacherAndStatusAndUnknownIsNotFound() {
        long first = service.create(createRequest("teacher-01")).id();
        service.create(createRequest("teacher-02"));
        service.submitEvidence(first, new SubmitTeachingEvidenceRequest(
                "REVISED_LESSON_PLAN", "lesson-plan-v2", null, "teacher-01"));

        assertThat(service.list(null, null, "teacher-01", null)).hasSize(1);
        assertThat(service.list("CLASS", "class-01", null, null)).hasSize(2);
        assertThat(service.list(null, null, null, TeachingIssueStatus.EVIDENCE_SUBMITTED)).hasSize(1);
        assertThat(service.list(null, null, null, TeachingIssueStatus.ASSIGNED)).hasSize(1);
        assertThatThrownBy(() -> service.detail(999L))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("TEACHING_ISSUE_NOT_FOUND"));
    }

    private static CreateTeachingIssueRequest createRequest(String teacherId) {
        return new CreateTeachingIssueRequest(
                "CLASS", "class-01", "备课提问环节不足", "课堂提问较少",
                "LESSON_PLAN", "lesson-plan-2026-12-23", teacherId, "补充课堂提问环节的设计说明", "supervisor-01");
    }

    private static final class InMemoryTeachingIssueRepository implements TeachingIssueRepository {

        private final Map<Long, TeachingIssue> issues = new LinkedHashMap<>();
        private final Map<Long, TeachingEvidence> evidences = new LinkedHashMap<>();
        private final AtomicLong issueSeq = new AtomicLong();
        private final AtomicLong evidenceSeq = new AtomicLong();

        @Override
        public TeachingIssue saveIssue(TeachingIssue issue) {
            TeachingIssue saved = new TeachingIssue(issueSeq.incrementAndGet(), issue.scopeType(), issue.scopeRef(),
                    issue.title(), issue.description(), issue.recordType(), issue.recordRef(), issue.teacherId(),
                    issue.requirement(), issue.status(), issue.createdBy(), issue.followUpReason(), issue.closedBy(),
                    issue.closedAt(), issue.closeType(), issue.closeNote(), issue.createdAt(), issue.updatedAt());
            issues.put(saved.id(), saved);
            return saved;
        }

        @Override
        public TeachingIssue updateIssue(TeachingIssue issue) {
            issues.put(issue.id(), issue);
            return issue;
        }

        @Override
        public Optional<TeachingIssue> findIssueById(long id) {
            return Optional.ofNullable(issues.get(id));
        }

        @Override
        public List<TeachingIssue> findAllIssues() {
            return issues.values().stream()
                    .sorted(Comparator.comparing(TeachingIssue::id).reversed())
                    .toList();
        }

        @Override
        public TeachingEvidence saveEvidence(TeachingEvidence evidence) {
            TeachingEvidence saved = new TeachingEvidence(evidenceSeq.incrementAndGet(), evidence.issueId(),
                    evidence.evidenceType(), evidence.evidenceRef(), evidence.description(), evidence.submittedBy(),
                    evidence.outcome(), evidence.submittedAt(), evidence.reviewedAt());
            evidences.put(saved.id(), saved);
            return saved;
        }

        @Override
        public TeachingEvidence updateEvidence(TeachingEvidence evidence) {
            evidences.put(evidence.id(), evidence);
            return evidence;
        }

        @Override
        public List<TeachingEvidence> findEvidenceList(long issueId) {
            return new ArrayList<>(evidences.values()).stream()
                    .filter(item -> item.issueId() == issueId)
                    .sorted(Comparator.comparing(TeachingEvidence::id))
                    .toList();
        }
    }
}
