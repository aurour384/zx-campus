package com.zxcampus.teaching.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.EvidenceReferenceView;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.SessionRecordEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.entity.SubmissionReviewEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.SessionRecordMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
import com.zxcampus.teaching.mapper.SubmissionReviewMapper;
import com.zxcampus.teaching.support.TeachingAccess;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EvidenceReferenceServiceTest {

    @Mock
    private SessionRecordMapper sessionRecordMapper;

    @Mock
    private SubmissionMapper submissionMapper;

    @Mock
    private SubmissionReviewMapper reviewMapper;

    @Mock
    private AssignmentBatchMapper batchMapper;

    @Mock
    private AcademicLookupMapper academicLookup;

    @Mock
    private TeachingAccess access;

    private EvidenceReferenceService service;

    private final PlatformUserPrincipal admin = new PlatformUserPrincipal(
            1L, "admin", "hash", "平台管理员", "ACTIVE", List.of("ADMIN"));
    private final PlatformUserPrincipal teacher = new PlatformUserPrincipal(
            2001L, "teacher", "hash", "张豪", "ACTIVE", List.of("TEACHER"));

    @BeforeEach
    void setUp() {
        service = new EvidenceReferenceService(
                sessionRecordMapper, submissionMapper, reviewMapper, batchMapper, academicLookup, access);
        when(access.isAdmin(admin)).thenReturn(true);
        when(access.isAdmin(teacher)).thenReturn(false);
        when(access.accessibleClassIds(teacher)).thenReturn(List.of(1001L));
    }

    @Test
    void adminReadsRecordsSubmissionsAndReviewsAsReferenceNumbers() {
        when(batchMapper.selectList(any())).thenReturn(List.of(batch(6L, 1001L, "D2 联调批次")));
        when(sessionRecordMapper.selectList(any())).thenReturn(List.of(record(11L, 5003L, 1001L)));
        when(submissionMapper.selectList(any())).thenReturn(List.of(submission(21L, 6L, 3001L, 1001L, 2)));
        when(reviewMapper.selectList(any())).thenReturn(List.of(review(31L, 21L, 6L, 3001L, 2)));
        when(academicLookup.findStudentName(3001L)).thenReturn("陈思宁");

        List<EvidenceReferenceView> items = service.list(admin, null, null, null, null, null, 50);

        assertThat(items).hasSize(3);
        assertThat(items).extracting(EvidenceReferenceView::referenceNo)
                .containsExactlyInAnyOrder("TR-RECORD-11", "TR-SUBMISSION-21", "TR-REVIEW-31");
        assertThat(items).extracting(EvidenceReferenceView::recordType)
                .containsExactlyInAnyOrder("TEACHING_RECORD", "SUBMISSION_VERSION", "FEEDBACK");
        EvidenceReferenceView submissionRef = items.stream()
                .filter(item -> "SUBMISSION_VERSION".equals(item.recordType()))
                .findFirst().orElseThrow();
        assertThat(submissionRef.detailPath())
                .isEqualTo("/api/v1/teaching/assignment-batches/6/submissions/21");
        assertThat(submissionRef.summary()).contains("陈思宁").contains("PASSED");
        EvidenceReferenceView recordRef = items.stream()
                .filter(item -> "TEACHING_RECORD".equals(item.recordType()))
                .findFirst().orElseThrow();
        assertThat(recordRef.detailPath()).isEqualTo("/api/v1/teaching/sessions/5003/records");
    }

    @Test
    void teacherIsCheckedAgainstClassScopeAndTypeFilterApplies() {
        when(batchMapper.selectList(any())).thenReturn(List.of());
        when(reviewMapper.selectList(any())).thenReturn(List.of());

        List<EvidenceReferenceView> items = service.list(teacher, "1001", null, null, null, "FEEDBACK", 50);

        verify(access).requireClassTeacher(teacher, 1001L);
        assertThat(items).isEmpty();
    }

    @Test
    void unknownTypeIsRejectedWith400() {
        assertThatThrownBy(() -> service.list(admin, null, null, null, null, "UNKNOWN", 50))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("VALIDATION_ERROR");
                });
    }

    @Test
    void studentIdFilterDropsClassLevelRecords() {
        when(batchMapper.selectList(any())).thenReturn(List.of(batch(6L, 1001L, "D2 联调批次")));
        when(submissionMapper.selectList(any())).thenReturn(List.of());
        when(reviewMapper.selectList(any())).thenReturn(List.of());

        List<EvidenceReferenceView> items = service.list(admin, null, null, null, "3001", null, 50);

        assertThat(items).isEmpty();
        verify(sessionRecordMapper, org.mockito.Mockito.never()).selectList(any());
        verify(submissionMapper).selectList(any());
    }

    private static AssignmentBatchEntity batch(Long id, Long classId, String title) {
        AssignmentBatchEntity entity = new AssignmentBatchEntity();
        entity.setId(id);
        entity.setClassId(classId);
        entity.setTitle(title);
        return entity;
    }

    private static SessionRecordEntity record(Long id, Long sessionId, Long classId) {
        SessionRecordEntity entity = new SessionRecordEntity();
        entity.setId(id);
        entity.setSessionId(sessionId);
        entity.setClassId(classId);
        entity.setActualContent("组件通信与状态管理");
        entity.setProgressNote("本节完成 32/35 人");
        entity.setActualEndAt(LocalDateTime.of(2026, 12, 25, 2, 0));
        return entity;
    }

    private static SubmissionEntity submission(Long id, Long batchId, Long studentId, Long classId, int versionNo) {
        SubmissionEntity entity = new SubmissionEntity();
        entity.setId(id);
        entity.setBatchId(batchId);
        entity.setStudentId(studentId);
        entity.setClassId(classId);
        entity.setVersionNo(versionNo);
        entity.setStatus("PASSED");
        entity.setSubmittedAt(LocalDateTime.of(2026, 12, 24, 8, 0));
        return entity;
    }

    private static SubmissionReviewEntity review(
            Long id, Long submissionId, Long batchId, Long studentId, int versionNo) {
        SubmissionReviewEntity entity = new SubmissionReviewEntity();
        entity.setId(id);
        entity.setSubmissionId(submissionId);
        entity.setBatchId(batchId);
        entity.setStudentId(studentId);
        entity.setVersionNo(versionNo);
        entity.setDecision("PASSED");
        entity.setComment("通过：结构清晰");
        entity.setRoundNo(1);
        entity.setReviewedAt(LocalDateTime.of(2026, 12, 24, 9, 0));
        return entity;
    }
}
