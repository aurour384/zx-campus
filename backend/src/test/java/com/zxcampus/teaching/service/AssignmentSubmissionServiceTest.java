package com.zxcampus.teaching.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.common.api.MissingItemsException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.SubmissionReceiptView;
import com.zxcampus.teaching.dto.SubmissionRequest;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.BatchItemEntity;
import com.zxcampus.teaching.entity.BatchReceiverEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.entity.SubmissionItemEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.BatchItemMapper;
import com.zxcampus.teaching.mapper.BatchReceiverMapper;
import com.zxcampus.teaching.mapper.SubmissionItemMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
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
    private BatchItemMapper batchItemMapper;

    @Mock
    private BatchReceiverMapper receiverMapper;

    @Mock
    private AssignmentBatchMapper batchMapper;

    @Mock
    private AcademicLookupMapper academicLookup;

    @Mock
    private TeachingAccess access;

    private AssignmentSubmissionService service;

    private final PlatformUserPrincipal student = new PlatformUserPrincipal(
            3001L, "student", "hash", "陈思宁", "ACTIVE", List.of("STUDENT"));

    @BeforeEach
    void setUp() {
        TeachingEntityMetadata.init(SubmissionEntity.class, SubmissionItemEntity.class,
                BatchItemEntity.class, BatchReceiverEntity.class);
        service = new AssignmentSubmissionService(submissionMapper, submissionItemMapper, batchItemMapper,
                receiverMapper, batchMapper, academicLookup, access);
        when(access.requireStudent(any())).thenReturn(new TeachingAccess.StudentIdentity(3001L, 1001L));
        when(batchMapper.selectById(100L)).thenReturn(publishedBatch());
        when(receiverMapper.selectOne(any())).thenReturn(receiver());
        when(submissionMapper.selectCount(any())).thenReturn(0L);
        when(batchItemMapper.selectList(any())).thenReturn(batchItems());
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
    void duplicateFirstSubmissionGets409() {
        when(submissionMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.submit(student, "100", validRequest()))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("SUBMISSION_ALREADY_EXISTS");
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

    private static SubmissionRequest validRequest() {
        return new SubmissionRequest(
                "首次提交", "https://github.com/aurour384/zx-campus", "https://github.com/aurour384/zx-campus/tree/feat/student-3001",
                List.of(
                        new SubmissionRequest.Item("10", "需求文档正文", null, null),
                        new SubmissionRequest.Item("11", null, null,
                                "https://github.com/aurour384/zx-campus/tree/feat/student-3001")));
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
