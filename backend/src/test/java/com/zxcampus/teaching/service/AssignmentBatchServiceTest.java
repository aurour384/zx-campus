package com.zxcampus.teaching.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.BatchCreateRequest;
import com.zxcampus.teaching.dto.BatchPatchRequest;
import com.zxcampus.teaching.dto.BatchSummaryView;
import com.zxcampus.teaching.dto.BatchView;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.BatchItemEntity;
import com.zxcampus.teaching.entity.BatchReceiverEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.BatchItemMapper;
import com.zxcampus.teaching.mapper.BatchReceiverMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
import com.zxcampus.teaching.support.ChangeLogWriter;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingEntityMetadata;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssignmentBatchServiceTest {

    @Mock
    private AssignmentBatchMapper batchMapper;

    @Mock
    private BatchReceiverMapper receiverMapper;

    @Mock
    private BatchItemMapper itemMapper;

    @Mock
    private SubmissionMapper submissionMapper;

    @Mock
    private AcademicLookupMapper academicLookup;

    @Mock
    private TeachingAccess access;

    @Mock
    private ChangeLogWriter changeLogWriter;

    private AssignmentBatchService service;

    private final PlatformUserPrincipal teacher = new PlatformUserPrincipal(
            2001L, "teacher", "hash", "张豪", "ACTIVE", List.of("TEACHER"));

    @BeforeEach
    void setUp() {
        TeachingEntityMetadata.init(AssignmentBatchEntity.class, BatchReceiverEntity.class,
                BatchItemEntity.class, SubmissionEntity.class);
        service = new AssignmentBatchService(
                batchMapper, receiverMapper, itemMapper, submissionMapper, academicLookup, access, changeLogWriter);
        when(access.requireTeacher(any())).thenReturn(2001L);
        when(access.isAdmin(any())).thenReturn(false);
    }

    @Test
    void publishRejectsEmptyReceiverListWith400() {
        when(batchMapper.selectById(100L)).thenReturn(sampleBatch("DRAFT", LocalDateTime.now()));
        when(receiverMapper.selectList(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.publish(teacher, "100"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("EMPTY_RECEIVER_LIST");
                });
        verify(batchMapper, never()).update(any(), any());
    }

    @Test
    void publishRejectsReceiverFromAnotherClassWith403() {
        when(batchMapper.selectById(100L)).thenReturn(sampleBatch("DRAFT", LocalDateTime.now()));
        when(receiverMapper.selectList(any())).thenReturn(List.of(receiver(3003L)));
        when(academicLookup.findStudentClassId(3003L)).thenReturn(1002L);

        assertThatThrownBy(() -> service.publish(teacher, "100"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("CROSS_CLASS_RECEIVER");
                });
    }

    @Test
    void publishWholeClassRequiresAllRosterStudents() {
        when(batchMapper.selectById(100L)).thenReturn(sampleBatch("DRAFT", LocalDateTime.now()));
        when(receiverMapper.selectList(any())).thenReturn(List.of(receiver(3001L)));
        when(academicLookup.findStudentClassId(anyLong())).thenReturn(1001L);
        when(academicLookup.findStudentIdsByClass(1001L)).thenReturn(List.of(3001L, 3002L));

        assertThatThrownBy(() -> service.publish(teacher, "100"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("RECEIVER_LIST_MISMATCH");
                });
    }

    @Test
    void publishSetsReceiverCountAndPublishedStatus() {
        AssignmentBatchEntity batch = sampleBatch("DRAFT", LocalDateTime.now());
        when(batchMapper.selectById(100L)).thenReturn(batch);
        when(receiverMapper.selectList(any())).thenReturn(List.of(receiver(3001L), receiver(3002L)));
        when(academicLookup.findStudentClassId(anyLong())).thenReturn(1001L);
        when(academicLookup.findStudentIdsByClass(1001L)).thenReturn(List.of(3001L, 3002L));
        when(batchMapper.update(any(), any())).thenReturn(1);

        var result = service.publish(teacher, "100");

        assertThat(result.status()).isEqualTo("PUBLISHED");
        assertThat(result.receiverCount()).isEqualTo(2);
        assertThat(result.batchNo()).isEqualTo("AB-20261224-001");
        verify(batchMapper).update(any(), any());
    }

    @Test
    void createRejectsCrossClassReceiverBeforeInsert() {
        when(academicLookup.countClass(1001L)).thenReturn(1L);
        when(academicLookup.findClassCourseVersionId(1001L)).thenReturn(4001L);
        when(academicLookup.findStudentName(3003L)).thenReturn("外班学生");
        when(academicLookup.findStudentClassId(3003L)).thenReturn(1002L);

        assertThatThrownBy(() -> service.create(teacher, createRequest(List.of("3003"))))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("CROSS_CLASS_RECEIVER");
                });
        verify(batchMapper, never()).insert(any(AssignmentBatchEntity.class));
    }

    @Test
    void concurrentDuplicateBatchNoReturns409() {
        when(academicLookup.countClass(1001L)).thenReturn(1L);
        when(academicLookup.findClassCourseVersionId(1001L)).thenReturn(4001L);
        when(batchMapper.findMaxBatchNo(any())).thenReturn(null);
        when(batchMapper.insert(any(AssignmentBatchEntity.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry 'AB-20261224-001' for key 'assignment_batch.uk_batch_no'"));

        assertThatThrownBy(() -> service.create(teacher, createRequest(List.of())))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("DUPLICATE_BATCH_NO");
                });
    }

    @Test
    void patchingPublishedDueDateRequiresReasonAndWritesChangeLog() {
        AssignmentBatchEntity batch = sampleBatch("PUBLISHED", LocalDateTime.now());
        batch.setDueAt(LocalDateTime.now().plusDays(1));
        when(batchMapper.selectById(100L)).thenReturn(batch);

        assertThatThrownBy(() -> service.patch(teacher, "100",
                new BatchPatchRequest(null, null, null, null, null, "2026-12-28T23:59:00+08:00", " ", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("REASON_REQUIRED");
                });

        when(batchMapper.update(any(), any())).thenReturn(1);
        service.patch(teacher, "100",
                new BatchPatchRequest(null, null, null, null, null, "2026-12-28T23:59:00+08:00", "学生申请延后", null));

        ArgumentCaptor<String> field = ArgumentCaptor.forClass(String.class);
        verify(changeLogWriter).write(eq("ASSIGNMENT_BATCH"), eq(100L), field.capture(), any(), any(), eq("学生申请延后"), eq(2001L));
        assertThat(field.getValue()).isEqualTo("due_at");
    }

    @Test
    void publishedBatchRejectsContentChanges() {
        when(batchMapper.selectById(100L)).thenReturn(sampleBatch("PUBLISHED", LocalDateTime.now()));

        assertThatThrownBy(() -> service.patch(teacher, "100",
                new BatchPatchRequest("新标题", null, null, null, null, null, "改标题", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("PUBLISHED_FIELD_NOT_EDITABLE");
                });
    }

    @Test
    void staleVersionReturns409() {
        when(batchMapper.selectById(100L)).thenReturn(sampleBatch("DRAFT", LocalDateTime.now()));

        assertThatThrownBy(() -> service.patch(teacher, "100",
                new BatchPatchRequest("新标题", null, null, null, null, null, null, 7)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("BATCH_VERSION_CONFLICT");
                });
    }

    @Test
    void createBuildsDraftWithItemsAndReceivers() {
        when(academicLookup.countClass(1001L)).thenReturn(1L);
        when(academicLookup.findClassCourseVersionId(1001L)).thenReturn(4001L);
        when(academicLookup.findStudentName(anyLong())).thenReturn("学生");
        when(academicLookup.findStudentClassId(anyLong())).thenReturn(1001L);
        when(batchMapper.findMaxBatchNo(any()))
                .thenReturn("AB-" + todayKey() + "-004");
        when(batchMapper.insert(any(AssignmentBatchEntity.class))).thenAnswer(invocation -> {
            AssignmentBatchEntity entity = invocation.getArgument(0);
            entity.setId(101L);
            return 1;
        });
        when(receiverMapper.selectList(any())).thenReturn(List.of(receiver(3001L)));
        BatchItemEntity item = new BatchItemEntity();
        item.setId(10L);
        item.setItemCode("REQ_DOC");
        item.setItemName("需求文档");
        item.setItemType("TEXT");
        item.setRequiredFlag(true);
        item.setSortNo(0);
        when(itemMapper.selectList(any())).thenReturn(List.of(item));

        BatchView view = service.create(teacher, createRequest(List.of("3001")));

        assertThat(view.status()).isEqualTo("DRAFT");
        assertThat(view.batchNo()).isEqualTo("AB-" + todayKey() + "-005");
        assertThat(view.receiverCount()).isZero();
        assertThat(view.items()).hasSize(1);
        verify(receiverMapper).insert(any(BatchReceiverEntity.class));
        verify(itemMapper).insert(any(BatchItemEntity.class));
    }

    /** 批次号按当天日期生成，断言不能写死日期，否则跨日必红。 */
    private static String todayKey() {
        return java.time.LocalDate.now(com.zxcampus.teaching.support.TeachingTime.DISPLAY_ZONE)
                .format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
    }

    private BatchCreateRequest createRequest(List<String> receivers) {        return new BatchCreateRequest(
                "1001", "4001", null, "首次作业", "完成需求文档", null, null, null, null,
                "WHOLE_CLASS", "2026-12-28T23:59:00+08:00",
                List.of(new BatchCreateRequest.Item("REQ_DOC", "需求文档", "TEXT", true, 0, null)),
                receivers);
    }

    /** 丙01：管理员不绑定教师档案，也不需要班级教师范围，可看全量批次。 */
    @Test
    void adminListsAllBatchesWithoutTeacherProfileOrClassScope() {
        PlatformUserPrincipal admin = new PlatformUserPrincipal(
                1L, "admin", "hash", "平台管理员", "ACTIVE", List.of("ADMIN"));
        when(access.isAdmin(admin)).thenReturn(true);
        when(access.accessibleClassIds(admin)).thenReturn(List.of(1001L, 1002L));
        when(batchMapper.selectList(any())).thenReturn(List.of(sampleBatch("PUBLISHED", LocalDateTime.now())));
        when(submissionMapper.selectCount(any())).thenReturn(0L);

        List<BatchSummaryView> list = service.list(admin, null, null);

        assertThat(list).hasSize(1);
        verify(access, never()).requireTeacher(any());
        verify(access, never()).requireClassTeacher(any(), any());
    }

    /** 丙01：管理员可按批次号直接打开详情，不受班级教师范围限制。 */
    @Test
    void adminOpensBatchDetailWithoutClassTeacherBinding() {
        PlatformUserPrincipal admin = new PlatformUserPrincipal(
                1L, "admin", "hash", "平台管理员", "ACTIVE", List.of("ADMIN"));
        when(access.isAdmin(admin)).thenReturn(true);
        when(batchMapper.selectById(100L)).thenReturn(sampleBatch("PUBLISHED", LocalDateTime.now()));
        when(itemMapper.selectList(any())).thenReturn(List.of());
        when(receiverMapper.selectList(any())).thenReturn(List.of());

        BatchView view = service.detail(admin, "100");

        assertThat(view.batchId()).isEqualTo("100");
        verify(access, never()).requireClassTeacher(any(), any());
    }

    private static AssignmentBatchEntity sampleBatch(String status, LocalDateTime now) {
        AssignmentBatchEntity batch = new AssignmentBatchEntity();
        batch.setId(100L);
        batch.setBatchNo("AB-20261224-001");
        batch.setClassId(1001L);
        batch.setCourseVersionId(4001L);
        batch.setTeacherId(2001L);
        batch.setTitle("首次作业");
        batch.setTaskDescription("说明");
        batch.setScopeType("WHOLE_CLASS");
        batch.setStatus(status);
        batch.setReceiverCount(0);
        batch.setVersion(0);
        batch.setDueAt(now.plusDays(2));
        batch.setCreatedAt(now);
        return batch;
    }

    private static BatchReceiverEntity receiver(Long studentId) {
        BatchReceiverEntity receiver = new BatchReceiverEntity();
        receiver.setBatchId(100L);
        receiver.setStudentId(studentId);
        receiver.setClassId(1001L);
        receiver.setReceivedAt(LocalDateTime.now());
        return receiver;
    }
}
