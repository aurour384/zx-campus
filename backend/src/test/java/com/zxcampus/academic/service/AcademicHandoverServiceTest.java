package com.zxcampus.academic.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.academic.dto.TeacherHandoverRequest;
import com.zxcampus.academic.dto.TeacherHandoverView;
import com.zxcampus.academic.entity.ClassEntity;
import com.zxcampus.academic.entity.SessionEntity;
import com.zxcampus.academic.entity.TeacherEntity;
import com.zxcampus.academic.entity.TeachingAssignmentEntity;
import com.zxcampus.academic.mapper.ClassMapper;
import com.zxcampus.academic.mapper.SessionMapper;
import com.zxcampus.academic.mapper.TeacherMapper;
import com.zxcampus.academic.mapper.TeachingAssignmentMapper;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.LessonPrepEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.entity.SubmissionReviewEntity;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.LessonPrepMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
import com.zxcampus.teaching.mapper.SubmissionReviewMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AcademicHandoverServiceTest {

    @Mock
    private TeacherMapper teacherMapper;
    @Mock
    private ClassMapper classMapper;
    @Mock
    private TeachingAssignmentMapper assignmentMapper;
    @Mock
    private SessionMapper sessionMapper;
    @Mock
    private AssignmentBatchMapper batchMapper;
    @Mock
    private SubmissionMapper submissionMapper;
    @Mock
    private SubmissionReviewMapper reviewMapper;
    @Mock
    private LessonPrepMapper lessonPrepMapper;

    private AcademicHandoverService service;

    @BeforeEach
    void setUp() {
        service = new AcademicHandoverService(teacherMapper, classMapper, assignmentMapper,
                sessionMapper, batchMapper, submissionMapper, reviewMapper, lessonPrepMapper);
    }

    @Test
    void handoverTransfersCurrentDutiesAndPendingItemsWithoutRewritingHistory() {
        when(teacherMapper.selectById(2001L)).thenReturn(teacher(2001L, "张豪"));
        when(teacherMapper.selectById(2002L)).thenReturn(teacher(2002L, "接任老师"));
        when(classMapper.selectList(any())).thenReturn(List.of(schoolClass(1001L, 2001L)));
        when(assignmentMapper.selectList(any())).thenReturn(List.of(assignment(11L, 2001L)));
        when(assignmentMapper.selectCount(any())).thenReturn(0L);
        when(batchMapper.selectList(any())).thenReturn(List.of(batch(7L, 2001L)));
        when(submissionMapper.selectCount(any())).thenReturn(1L);
        when(lessonPrepMapper.selectList(any())).thenReturn(List.of(prep(3L, 2001L, "SUBMITTED")));
        when(sessionMapper.selectCount(any())).thenReturn(4L);
        when(reviewMapper.selectCount(any())).thenReturn(2L);
        when(lessonPrepMapper.selectCount(any())).thenReturn(1L);

        TeacherHandoverView view = service.handover("2001", new TeacherHandoverRequest("2002", "岗位调整"));

        assertThat(view.transferredClassIds()).containsExactly("1001");
        assertThat(view.transferredAssignmentIds()).containsExactly("11");
        assertThat(view.transferredBatchIds()).containsExactly("7");
        assertThat(view.transferredPrepIds()).containsExactly("3");
        assertThat(view.preservedSessionCount()).isEqualTo(4);
        assertThat(view.preservedReviewCount()).isEqualTo(2);
        assertThat(view.preservedConfirmedPrepCount()).isEqualTo(1);

        ArgumentCaptor<ClassEntity> classCaptor = ArgumentCaptor.forClass(ClassEntity.class);
        verify(classMapper).updateById(classCaptor.capture());
        assertThat(classCaptor.getValue().getHeadTeacherId()).isEqualTo(2002L);

        ArgumentCaptor<TeachingAssignmentEntity> assignmentCaptor =
                ArgumentCaptor.forClass(TeachingAssignmentEntity.class);
        verify(assignmentMapper).updateById(assignmentCaptor.capture());
        assertThat(assignmentCaptor.getValue().getTeacherId()).isEqualTo(2002L);

        ArgumentCaptor<AssignmentBatchEntity> batchCaptor = ArgumentCaptor.forClass(AssignmentBatchEntity.class);
        verify(batchMapper).updateById(batchCaptor.capture());
        assertThat(batchCaptor.getValue().getTeacherId()).isEqualTo(2002L);

        ArgumentCaptor<LessonPrepEntity> prepCaptor = ArgumentCaptor.forClass(LessonPrepEntity.class);
        verify(lessonPrepMapper).updateById(prepCaptor.capture());
        assertThat(prepCaptor.getValue().getTeacherId()).isEqualTo(2002L);
        assertThat(prepCaptor.getValue().getStatus()).isEqualTo("SUBMITTED");
        verify(sessionMapper, never()).updateById(any(SessionEntity.class));
        verify(reviewMapper, never()).updateById(any(SubmissionReviewEntity.class));
    }

    @Test
    void handoverRevokesAssignmentWhenSuccessorAlreadyOwnsSamePlanItem() {
        when(teacherMapper.selectById(2001L)).thenReturn(teacher(2001L, "张豪"));
        when(teacherMapper.selectById(2002L)).thenReturn(teacher(2002L, "接任老师"));
        when(classMapper.selectList(any())).thenReturn(List.of());
        when(assignmentMapper.selectList(any())).thenReturn(List.of(assignment(11L, 2001L)));
        when(assignmentMapper.selectCount(any())).thenReturn(1L);
        when(batchMapper.selectList(any())).thenReturn(List.of());
        when(lessonPrepMapper.selectList(any())).thenReturn(List.of());
        when(sessionMapper.selectCount(any())).thenReturn(0L);
        when(reviewMapper.selectCount(any())).thenReturn(0L);
        when(lessonPrepMapper.selectCount(any())).thenReturn(0L);

        TeacherHandoverView view = service.handover("2001", new TeacherHandoverRequest("2002", null));

        assertThat(view.skippedAssignmentIds()).containsExactly("11");
        assertThat(view.transferredAssignmentIds()).isEmpty();
        ArgumentCaptor<TeachingAssignmentEntity> captor = ArgumentCaptor.forClass(TeachingAssignmentEntity.class);
        verify(assignmentMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("REVOKED");
        assertThat(captor.getValue().getTeacherId()).isEqualTo(2001L);
    }

    @Test
    void handoverRejectsSameTeacherAndInactiveSuccessor() {
        when(teacherMapper.selectById(2001L)).thenReturn(teacher(2001L, "张豪"));
        assertThatThrownBy(() -> service.handover("2001", new TeacherHandoverRequest("2001", null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        TeacherEntity inactive = teacher(2002L, "离职老师");
        inactive.setStatus("INACTIVE");
        when(teacherMapper.selectById(2002L)).thenReturn(inactive);
        assertThatThrownBy(() -> service.handover("2001", new TeacherHandoverRequest("2002", null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    private static TeacherEntity teacher(long id, String name) {
        TeacherEntity entity = new TeacherEntity();
        entity.setId(id);
        entity.setEmployeeNo("T" + id);
        entity.setName(name);
        entity.setStatus("ACTIVE");
        return entity;
    }

    private static ClassEntity schoolClass(long id, long headTeacherId) {
        ClassEntity entity = new ClassEntity();
        entity.setId(id);
        entity.setClassCode("C" + id);
        entity.setName("测试班");
        entity.setHeadTeacherId(headTeacherId);
        entity.setStatus("ACTIVE");
        return entity;
    }

    private static TeachingAssignmentEntity assignment(long id, long teacherId) {
        TeachingAssignmentEntity entity = new TeachingAssignmentEntity();
        entity.setId(id);
        entity.setTrainingPlanId(21L);
        entity.setCourseVersionId(4001L);
        entity.setOutlineItemId(5001L);
        entity.setTeacherId(teacherId);
        entity.setStatus("ACTIVE");
        return entity;
    }

    private static AssignmentBatchEntity batch(long id, long teacherId) {
        AssignmentBatchEntity entity = new AssignmentBatchEntity();
        entity.setId(id);
        entity.setTeacherId(teacherId);
        entity.setStatus("PUBLISHED");
        entity.setCreatedBy(teacherId);
        return entity;
    }

    private static LessonPrepEntity prep(long id, long teacherId, String status) {
        LessonPrepEntity entity = new LessonPrepEntity();
        entity.setId(id);
        entity.setTeacherId(teacherId);
        entity.setStatus(status);
        entity.setCreatedBy(teacherId);
        entity.setUpdatedAt(LocalDateTime.now());
        return entity;
    }
}
