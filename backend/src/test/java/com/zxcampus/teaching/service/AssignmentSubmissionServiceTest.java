package com.zxcampus.teaching.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.common.api.MissingItemsException;
import com.zxcampus.platform.entity.PlatformFileEntity;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformFileService;
import com.zxcampus.teaching.dto.PendingSubmissionView;
import com.zxcampus.teaching.dto.SubmissionReceiptView;
import com.zxcampus.teaching.dto.SubmissionRequest;
import com.zxcampus.teaching.dto.SubmissionReviewRequest;
import com.zxcampus.teaching.dto.SubmissionReviewView;
import com.zxcampus.teaching.dto.SubmissionView;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.BatchItemEntity;
import com.zxcampus.teaching.entity.BatchReceiverEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.entity.SubmissionItemEntity;
import com.zxcampus.teaching.entity.SubmissionReviewEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.BatchItemMapper;
import com.zxcampus.teaching.mapper.BatchReceiverMapper;
import com.zxcampus.teaching.mapper.SubmissionItemMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
import com.zxcampus.teaching.mapper.SubmissionReviewMapper;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingEntityMetadata;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssignmentSubmissionServiceTest {

    @Mock
    private SubmissionMapper submissionMapper;

    @Mock
    private SubmissionItemMapper submissionItemMapper;

    @Mock
    private SubmissionReviewMapper reviewMapper;

    @Mock
    private BatchItemMapper batchItemMapper;

    @Mock
    private BatchReceiverMapper receiverMapper;

    @Mock
    private AssignmentBatchMapper batchMapper;

    @Mock
    private AcademicLookupMapper academicLookup;

    @Mock
    private TeachingAccess access;

    @Mock
    private PlatformFileService fileService;

    private AssignmentSubmissionService service;

    private final PlatformUserPrincipal student = new PlatformUserPrincipal(
            3001L, "student", "hash", "陈思宁", "ACTIVE", List.of("STUDENT"));
    private final PlatformUserPrincipal teacher = new PlatformUserPrincipal(
            2001L, "teacher", "hash", "王老师", "ACTIVE", List.of("TEACHER"));

    @BeforeEach
    void setUp() {
        TeachingEntityMetadata.init(SubmissionEntity.class, SubmissionItemEntity.class,
                BatchItemEntity.class, BatchReceiverEntity.class, SubmissionReviewEntity.class);
        service = new AssignmentSubmissionService(submissionMapper, submissionItemMapper, reviewMapper,
                batchItemMapper, receiverMapper, batchMapper, academicLookup, access, fileService);
        when(access.requireStudent(any())).thenReturn(new TeachingAccess.StudentIdentity(3001L, 1001L));
        when(access.requireTeacher(any())).thenReturn(2001L);
        when(batchMapper.selectById(100L)).thenReturn(publishedBatch());
        when(receiverMapper.selectOne(any())).thenReturn(receiver());
        when(submissionMapper.selectCount(any())).thenReturn(0L);
        when(submissionMapper.selectList(any())).thenReturn(List.of());
        when(reviewMapper.selectList(any())).thenReturn(List.of());
        when(batchItemMapper.selectList(any())).thenReturn(batchItems());
        when(academicLookup.findStudentName(any())).thenReturn("陈思宁");
        when(academicLookup.findTeacherName(any())).thenReturn("王老师");
    }

    @Test
    void missingRequiredItemsReturnCodesAndPersistNothing() {
        SubmissionRequest request = new SubmissionRequest(
                "说明", "https://github.com/aurour384/zx-campus-individual", null,
                List.of(new SubmissionRequest.Item("10", "  ", null, null)));

        assertThatThrownBy(() -> service.submit(student, "100", request))
                .isInstanceOfSatisfying(MissingItemsException.class, ex -> {
                    assertThat(ex.getMissingItemCodes()).containsExactly("REQ_DOC", "BRANCH");
                });
        verify(submissionMapper, never()).insert(any(SubmissionEntity.class));
        verify(submissionItemMapper, never()).insert(any(SubmissionItemEntity.class));
    }

    @Test
    void referenceRepositoryCannotBeUsedAsPersonalWork() {
        SubmissionRequest valid = validRequest();
        SubmissionRequest request = new SubmissionRequest(
                valid.summary(), "https://github.com/teacher/reference", valid.branchUrl(), valid.items());

        assertThatThrownBy(() -> service.submit(student, "100", request))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("REFERENCE_REPO_NOT_ALLOWED");
                });
        verify(submissionMapper, never()).insert(any(SubmissionEntity.class));
    }

    @Test
    void studentOutsideReceiverListGets403() {
        when(receiverMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.submit(student, "100", validRequest()))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("NOT_RECEIVER");
                });
    }

    @Test
    void pendingVersionCannotBeSubmittedAgain() {
        when(submissionMapper.selectList(any())).thenReturn(List.of(submission(9001L, 1, "SUBMITTED")));

        assertThatThrownBy(() -> service.submit(student, "100", validRequest()))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("SUBMISSION_ALREADY_EXISTS");
                });
    }

    @Test
    void passedBatchCannotBeSubmittedAgain() {
        when(submissionMapper.selectList(any())).thenReturn(List.of(submission(9001L, 1, "PASSED")));

        assertThatThrownBy(() -> service.submit(student, "100", validRequest()))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("SUBMISSION_ALREADY_PASSED");
                });
    }

    @Test
    void concurrentDuplicateVersionGets409InsteadOf500() {
        when(submissionMapper.insert(any(SubmissionEntity.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry '100-3001-1' for key 'assignment_submission.uk_batch_student_version'"));

        assertThatThrownBy(() -> service.submit(student, "100", validRequest()))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("SUBMISSION_ALREADY_EXISTS");
                });
    }

    @Test
    void unknownBatchItemIsRejected() {
        SubmissionRequest request = new SubmissionRequest(
                null, null, null,
                List.of(new SubmissionRequest.Item("99", "内容", null, null)));

        assertThatThrownBy(() -> service.submit(student, "100", request))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("UNKNOWN_BATCH_ITEM");
                });
    }

    @Test
    void firstSubmissionReturnsReceiptWithVersionOneAndSnapshotNotice() {
        when(submissionMapper.insert(any(SubmissionEntity.class))).thenAnswer(invocation -> {
            SubmissionEntity entity = invocation.getArgument(0);
            entity.setId(9001L);
            return 1;
        });

        SubmissionReceiptView receipt = service.submit(student, "100", validRequest());

        assertThat(receipt.submissionId()).isEqualTo("9001");
        assertThat(receipt.versionNo()).isEqualTo(1);
        assertThat(receipt.status()).isEqualTo("SUBMITTED");
        assertThat(receipt.snapshotSaved()).isFalse();
        assertThat(receipt.snapshotNote()).contains("未留存");
        assertThat(receipt.submittedAt()).isNotNull();
        verify(submissionMapper).insert(any(SubmissionEntity.class));
        verify(submissionItemMapper, times(2)).insert(any(SubmissionItemEntity.class));
        verify(access, never()).requireTeacher(any());
    }

    @Test
    void firstSubmissionAfterDeadlineIsRejected() {
        AssignmentBatchEntity overdue = publishedBatch();
        overdue.setDueAt(LocalDateTime.now(java.time.ZoneOffset.UTC).minusHours(2));
        when(batchMapper.selectById(100L)).thenReturn(overdue);

        assertThatThrownBy(() -> service.submit(student, "100", validRequest()))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("DEADLINE_PASSED");
                });
        verify(submissionMapper, never()).insert(any(SubmissionEntity.class));
    }

    @Test
    void returnedVersionCanBeResubmittedAfterDeadlineAndKeepsPreviousLink() {
        AssignmentBatchEntity overdue = publishedBatch();
        overdue.setDueAt(LocalDateTime.now(java.time.ZoneOffset.UTC).minusHours(2));
        when(batchMapper.selectById(100L)).thenReturn(overdue);
        SubmissionEntity first = submission(9001L, 1, "RETURNED");
        when(submissionMapper.selectList(any())).thenReturn(List.of(first));
        when(submissionMapper.insert(any(SubmissionEntity.class))).thenAnswer(invocation -> {
            SubmissionEntity entity = invocation.getArgument(0);
            entity.setId(9002L);
            return 1;
        });

        SubmissionReceiptView receipt = service.submit(student, "100", validRequest());

        assertThat(receipt.versionNo()).isEqualTo(2);
        assertThat(receipt.status()).isEqualTo("SUBMITTED");
        verify(submissionMapper).insert(any(SubmissionEntity.class));
        verify(submissionItemMapper, times(2)).insert(any(SubmissionItemEntity.class));
    }

    @Test
    void resubmissionUsesNextVersionAndPreviousSubmissionId() {
        SubmissionEntity first = submission(9001L, 1, "RETURNED");
        when(submissionMapper.selectList(any())).thenReturn(List.of(first));
        when(submissionMapper.insert(any(SubmissionEntity.class))).thenAnswer(invocation -> {
            SubmissionEntity entity = invocation.getArgument(0);
            entity.setId(9002L);
            return 1;
        });

        service.submit(student, "100", validRequest());

        org.mockito.ArgumentCaptor<SubmissionEntity> captor =
                org.mockito.ArgumentCaptor.forClass(SubmissionEntity.class);
        verify(submissionMapper).insert(captor.capture());
        assertThat(captor.getValue().getVersionNo()).isEqualTo(2);
        assertThat(captor.getValue().getPreviousSubmissionId()).isEqualTo(9001L);
        assertThat(captor.getValue().getFirstSubmissionFlag()).isFalse();
    }

    @Test
    void reviewPassedMarksSubmissionPassedAndWritesRoundOne() {
        SubmissionEntity pending = submission(9001L, 1, "SUBMITTED");
        when(submissionMapper.selectById(9001L)).thenReturn(pending);
        when(reviewMapper.insert(any(SubmissionReviewEntity.class))).thenAnswer(invocation -> {
            SubmissionReviewEntity entity = invocation.getArgument(0);
            entity.setId(7001L);
            return 1;
        });

        SubmissionReviewView view = service.review(teacher, "100", "9001",
                new SubmissionReviewRequest("passed", "完成度好", null));

        assertThat(view.decision()).isEqualTo("PASSED");
        assertThat(view.roundNo()).isEqualTo(1);
        assertThat(view.reviewerName()).isEqualTo("王老师");
        assertThat(pending.getStatus()).isEqualTo("PASSED");
        assertThat(pending.getLatestReviewId()).isEqualTo(7001L);
        verify(submissionMapper).updateById(pending);
    }

    @Test
    void reviewReturnedRequiresRequiredFix() {
        when(submissionMapper.selectById(9001L)).thenReturn(submission(9001L, 1, "SUBMITTED"));

        assertThatThrownBy(() -> service.review(teacher, "100", "9001",
                new SubmissionReviewRequest("RETURNED", "分支里没有需求文档", "  ")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("REQUIRED_FIX_REQUIRED");
                });
        verify(reviewMapper, never()).insert(any(SubmissionReviewEntity.class));
    }

    @Test
    void reviewByTeacherOutsideClassIsForbidden() {
        doThrow(TeachingAccess.forbidden("NOT_CLASS_TEACHER", "无权操作该班级"))
                .when(access).requireClassTeacher(any(), any());

        assertThatThrownBy(() -> service.review(teacher, "100", "9001",
                new SubmissionReviewRequest("PASSED", "通过", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("NOT_CLASS_TEACHER");
                });
    }

    @Test
    void reviewOnSupersededVersionIsRejected() {
        when(submissionMapper.selectById(9001L)).thenReturn(submission(9001L, 1, "RETURNED"));
        when(submissionMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.review(teacher, "100", "9001",
                new SubmissionReviewRequest("PASSED", "通过", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("SUBMISSION_SUPERSEDED");
                });
    }

    @Test
    void secondReviewOnSameVersionCreatesRoundTwoAndSupersedesPrevious() {
        SubmissionEntity pending = submission(9001L, 1, "SUBMITTED");
        when(submissionMapper.selectById(9001L)).thenReturn(pending);
        SubmissionReviewEntity firstReview = review(7001L, 1, "RETURNED");
        when(reviewMapper.selectList(any())).thenReturn(List.of(firstReview));
        when(reviewMapper.insert(any(SubmissionReviewEntity.class))).thenAnswer(invocation -> {
            SubmissionReviewEntity entity = invocation.getArgument(0);
            entity.setId(7002L);
            return 1;
        });

        SubmissionReviewView view = service.review(teacher, "100", "9001",
                new SubmissionReviewRequest("PASSED", "补齐后通过", null));

        assertThat(view.roundNo()).isEqualTo(2);
        assertThat(firstReview.getSupersededById()).isEqualTo(7002L);
        assertThat(firstReview.getSupersededAt()).isNotNull();
        verify(reviewMapper).updateById(firstReview);
        assertThat(pending.getStatus()).isEqualTo("PASSED");
    }

    @Test
    void detailOfOldVersionStillShowsItsReturnedReview() {
        SubmissionEntity v1 = submission(9001L, 1, "RETURNED");
        SubmissionEntity v2 = submission(9002L, 2, "PASSED");
        v2.setPreviousSubmissionId(9001L);
        when(submissionMapper.selectById(9001L)).thenReturn(v1);
        when(submissionMapper.selectList(any())).thenReturn(List.of(v1, v2));
        SubmissionReviewEntity returned = review(7001L, 1, "RETURNED");
        SubmissionReviewEntity passed = review(7002L, 1, "PASSED");
        passed.setSubmissionId(9002L);
        passed.setVersionNo(2);
        when(reviewMapper.selectList(any())).thenReturn(List.of(returned, passed));

        SubmissionView view = service.detail(teacher, "100", "9001");

        assertThat(view.versionNo()).isEqualTo(1);
        assertThat(view.latestVersion()).isFalse();
        assertThat(view.resubmittable()).isFalse();
        assertThat(view.latestReview()).isNotNull();
        assertThat(view.latestReview().decision()).isEqualTo("RETURNED");
        assertThat(view.versions()).hasSize(2);
        assertThat(view.versions().get(0).reviews()).extracting("decision").containsExactly("RETURNED");
        assertThat(view.versions().get(1).reviews()).extracting("decision").containsExactly("PASSED");
        assertThat(view.versions().get(1).previousSubmissionId()).isEqualTo("9001");
    }

    @Test
    void fileItemBelongingToAnotherStudentIsRejectedBeforeInsert() {
        when(batchItemMapper.selectList(any())).thenReturn(fileBatchItem());
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "FILE_NOT_OWNED", "只能提交本人上传的文件"))
                .when(fileService).requireOwnedSubmissionFile(any(), eq("8101"), eq(1001L));
        SubmissionRequest request = new SubmissionRequest(
                null, null, null, List.of(new SubmissionRequest.Item("12", null, "8101", null)));

        assertThatThrownBy(() -> service.submit(student, "100", request))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("FILE_NOT_OWNED");
                });
        verify(submissionMapper, never()).insert(any(SubmissionEntity.class));
        verify(submissionItemMapper, never()).insert(any(SubmissionItemEntity.class));
    }

    @Test
    void ownClassSubmissionFileIsAccepted() {
        when(batchItemMapper.selectList(any())).thenReturn(fileBatchItem());
        PlatformFileEntity file = new PlatformFileEntity();
        file.setId(8101L);
        file.setUploadedBy(3001L);
        file.setPurpose("SUBMISSION");
        file.setClassId(1001L);
        when(fileService.requireOwnedSubmissionFile(any(), eq("8101"), eq(1001L))).thenReturn(file);
        when(submissionMapper.insert(any(SubmissionEntity.class))).thenAnswer(invocation -> {
            SubmissionEntity entity = invocation.getArgument(0);
            entity.setId(9001L);
            return 1;
        });
        SubmissionRequest request = new SubmissionRequest(
                null, null, null, List.of(new SubmissionRequest.Item("12", null, "8101", null)));

        SubmissionReceiptView receipt = service.submit(student, "100", request);

        assertThat(receipt.versionNo()).isEqualTo(1);
        verify(fileService).requireOwnedSubmissionFile(student, "8101", 1001L);
        verify(submissionItemMapper).insert(any(SubmissionItemEntity.class));
    }

    private static SubmissionRequest validRequest() {
        return new SubmissionRequest(
                "首次提交", "https://github.com/aurour384/zx-campus", "https://github.com/aurour384/zx-campus/tree/feat/student-3001",
                List.of(
                        new SubmissionRequest.Item("10", "需求文档正文", null, null),
                        new SubmissionRequest.Item("11", null, null,
                                "https://github.com/aurour384/zx-campus/tree/feat/student-3001")));
    }

    /** 丙01：管理员可看该批次全部提交，不要求班主任/分工绑定。 */
    @Test
    void adminListsBatchSubmissionsWithoutClassTeacherScope() {
        PlatformUserPrincipal admin = new PlatformUserPrincipal(
                1L, "admin", "hash", "平台管理员", "ACTIVE", List.of("ADMIN"));
        when(access.isAdmin(admin)).thenReturn(true);
        when(submissionMapper.selectList(any())).thenReturn(List.of(submission(9001L, 1, "PASSED")));

        List<PendingSubmissionView> list = service.listForTeacher(admin, "100", null);

        assertThat(list).hasSize(1);
        verify(access, never()).requireTeacher(any());
        verify(access, never()).requireClassTeacher(any(), any());
    }

    /** 丙01：管理员可打开提交详情（含版本与审核历史），审核结论可供统计复用。 */
    @Test
    void adminOpensSubmissionDetailWithoutClassTeacherScope() {
        PlatformUserPrincipal admin = new PlatformUserPrincipal(
                1L, "admin", "hash", "平台管理员", "ACTIVE", List.of("ADMIN"));
        when(access.isAdmin(admin)).thenReturn(true);
        when(submissionMapper.selectById(9001L)).thenReturn(submission(9001L, 1, "PASSED"));
        when(submissionMapper.selectList(any())).thenReturn(List.of(submission(9001L, 1, "PASSED")));

        SubmissionView view = service.detail(admin, "100", "9001");

        assertThat(view.submissionId()).isEqualTo("9001");
        verify(access, never()).requireClassTeacher(any(), any());
    }

    private static SubmissionEntity submission(Long id, int versionNo, String status) {
        SubmissionEntity entity = new SubmissionEntity();
        entity.setId(id);
        entity.setBatchId(100L);
        entity.setStudentId(3001L);
        entity.setClassId(1001L);
        entity.setVersionNo(versionNo);
        entity.setStatus(status);
        entity.setSubmittedAt(LocalDateTime.now().minusDays(1));
        entity.setFirstSubmissionFlag(versionNo == 1);
        entity.setSnapshotSaved(false);
        return entity;
    }

    private static SubmissionReviewEntity review(Long id, int roundNo, String decision) {
        SubmissionReviewEntity entity = new SubmissionReviewEntity();
        entity.setId(id);
        entity.setSubmissionId(9001L);
        entity.setBatchId(100L);
        entity.setStudentId(3001L);
        entity.setVersionNo(1);
        entity.setReviewerId(2001L);
        entity.setDecision(decision);
        entity.setComment("退回：分支缺需求文档");
        entity.setRequiredFix("补充需求文档到分支 feat/student-3001");
        entity.setRoundNo(roundNo);
        entity.setReviewedAt(LocalDateTime.now().minusHours(5));
        return entity;
    }

    private static AssignmentBatchEntity publishedBatch() {
        AssignmentBatchEntity batch = new AssignmentBatchEntity();
        batch.setId(100L);
        batch.setBatchNo("AB-20261224-001");
        batch.setClassId(1001L);
        batch.setCourseVersionId(4001L);
        batch.setTeacherId(2001L);
        batch.setTitle("首次作业");
        batch.setScopeType("WHOLE_CLASS");
        batch.setStatus("PUBLISHED");
        batch.setVersion(1);
        batch.setReferenceRepoUrl("https://github.com/teacher/reference");
        batch.setDueAt(LocalDateTime.now().plusDays(3));
        batch.setPublishedAt(LocalDateTime.now());
        return batch;
    }

    private static BatchReceiverEntity receiver() {
        BatchReceiverEntity receiver = new BatchReceiverEntity();
        receiver.setBatchId(100L);
        receiver.setStudentId(3001L);
        receiver.setClassId(1001L);
        receiver.setReceivedAt(LocalDateTime.now());
        return receiver;
    }

    private static List<BatchItemEntity> fileBatchItem() {
        BatchItemEntity file = new BatchItemEntity();
        file.setId(12L);
        file.setBatchId(100L);
        file.setItemCode("FILE_DOC");
        file.setItemName("交付文件");
        file.setItemType("FILE");
        file.setRequiredFlag(true);
        file.setSortNo(0);
        return List.of(file);
    }

    private static List<BatchItemEntity> batchItems() {
        BatchItemEntity text = new BatchItemEntity();
        text.setId(10L);
        text.setBatchId(100L);
        text.setItemCode("REQ_DOC");
        text.setItemName("需求文档");
        text.setItemType("TEXT");
        text.setRequiredFlag(true);
        text.setSortNo(0);
        BatchItemEntity branch = new BatchItemEntity();
        branch.setId(11L);
        branch.setBatchId(100L);
        branch.setItemCode("BRANCH");
        branch.setItemName("个人分支地址");
        branch.setItemType("BRANCH_URL");
        branch.setRequiredFlag(true);
        branch.setSortNo(1);
        return List.of(text, branch);
    }
}
