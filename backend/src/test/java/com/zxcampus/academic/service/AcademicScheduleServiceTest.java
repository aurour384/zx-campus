package com.zxcampus.academic.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.academic.dto.SessionRequest;
import com.zxcampus.academic.dto.SessionRescheduleRequest;
import com.zxcampus.academic.dto.SessionView;
import com.zxcampus.academic.dto.TeacherAssignmentRequest;
import com.zxcampus.academic.dto.TrainingPlanRequest;
import com.zxcampus.academic.dto.TrainingPlanView;
import com.zxcampus.academic.entity.ClassEntity;
import com.zxcampus.academic.entity.CourseOutlineItemEntity;
import com.zxcampus.academic.entity.CourseVersionEntity;
import com.zxcampus.academic.entity.SessionEntity;
import com.zxcampus.academic.entity.SessionRescheduleEntity;
import com.zxcampus.academic.entity.TeacherEntity;
import com.zxcampus.academic.entity.TeachingAssignmentEntity;
import com.zxcampus.academic.entity.TrainingPlanEntity;
import com.zxcampus.academic.mapper.ClassMapper;
import com.zxcampus.academic.mapper.CourseOutlineItemMapper;
import com.zxcampus.academic.mapper.CourseVersionMapper;
import com.zxcampus.academic.mapper.SessionMapper;
import com.zxcampus.academic.mapper.SessionRescheduleMapper;
import com.zxcampus.academic.mapper.TeacherMapper;
import com.zxcampus.academic.mapper.TeachingAssignmentMapper;
import com.zxcampus.academic.mapper.TrainingPlanMapper;
import com.zxcampus.common.api.ApiException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AcademicScheduleServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 24);

    @Mock private TrainingPlanMapper planMapper;
    @Mock private TeachingAssignmentMapper assignmentMapper;
    @Mock private SessionMapper sessionMapper;
    @Mock private SessionRescheduleMapper sessionRescheduleMapper;
    @Mock private CourseVersionMapper versionMapper;
    @Mock private CourseOutlineItemMapper itemMapper;
    @Mock private ClassMapper classMapper;
    @Mock private TeacherMapper teacherMapper;

    private AcademicScheduleService service;

    @BeforeEach
    void setUp() {
        service = new AcademicScheduleService(planMapper, assignmentMapper, sessionMapper,
                sessionRescheduleMapper, versionMapper, itemMapper, classMapper, teacherMapper);
    }

    @Test
    void overlappingSessionForSameClassIsRejectedWith409() {
        when(planMapper.selectById(1L)).thenReturn(plan(1L, 1001L, 4001L));
        when(itemMapper.selectById(10L)).thenReturn(lesson(10L, 4001L));
        when(assignmentMapper.selectCount(any())).thenReturn(1L);
        when(sessionMapper.selectList(any())).thenReturn(List.of(
                session(99L, 1001L, 2001L, "A101", LocalTime.of(9, 0), LocalTime.of(10, 30))));

        assertThatThrownBy(() -> service.createSession(sessionRequest(LocalTime.of(10, 0), LocalTime.of(11, 0))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("SESSION_CONFLICT");
                });
        verify(sessionMapper, never()).insert(any(SessionEntity.class));
    }

    @Test
    void backToBackSessionIsAllowed() {
        when(planMapper.selectById(1L)).thenReturn(plan(1L, 1001L, 4001L));
        when(itemMapper.selectById(10L)).thenReturn(lesson(10L, 4001L));
        when(assignmentMapper.selectCount(any())).thenReturn(1L);
        when(sessionMapper.selectList(any())).thenReturn(List.of(
                session(99L, 1001L, 2001L, "A101", LocalTime.of(9, 0), LocalTime.of(10, 0))));
        doAnswer(invocation -> {
            invocation.getArgument(0, SessionEntity.class).setId(1L);
            return 1;
        }).when(sessionMapper).insert(any(SessionEntity.class));

        SessionView created = service.createSession(sessionRequest(LocalTime.of(10, 0), LocalTime.of(11, 0)));

        assertThat(created.sessionId()).isEqualTo("1");
        assertThat(created.status()).isEqualTo("SCHEDULED");
        verify(sessionMapper).insert(any(SessionEntity.class));
    }

    @Test
    void endMustBeAfterStart() {
        assertThatThrownBy(() -> service.createSession(sessionRequest(LocalTime.of(10, 0), LocalTime.of(10, 0))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void createSessionRequiresActiveAssignment() {
        when(planMapper.selectById(1L)).thenReturn(plan(1L, 1001L, 4001L));
        when(itemMapper.selectById(10L)).thenReturn(lesson(10L, 4001L));
        when(assignmentMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service.createSession(sessionRequest(LocalTime.of(9, 0), LocalTime.of(10, 0))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(ex.getMessage()).contains("未分工"));
        verify(sessionMapper, never()).insert(any(SessionEntity.class));
    }

    @Test
    void createTrainingPlanArchivesPreviousPlanOnVersionSwitch() {
        when(classMapper.selectById(1001L)).thenReturn(new ClassEntity());
        when(versionMapper.selectById(4002L)).thenReturn(publishedVersion(4002L));
        TrainingPlanEntity oldPlan = plan(7L, 1001L, 4001L);
        when(planMapper.selectOne(any())).thenReturn(oldPlan, null);
        when(planMapper.insert(any(TrainingPlanEntity.class))).thenReturn(1);

        TrainingPlanView view = service.createTrainingPlan(new TrainingPlanRequest("1001", "4002", "新版计划"));

        assertThat("ARCHIVED").isEqualTo(oldPlan.getStatus());
        assertThat(view.courseVersionId()).isEqualTo("4002");
        assertThat(view.status()).isEqualTo("ACTIVE");
    }

    @Test
    void rescheduleRejectsCompletedSession() {
        SessionEntity completed = session(88L, 1001L, 2001L, "A101",
                LocalTime.of(9, 0), LocalTime.of(10, 0));
        completed.setStatus("COMPLETED");
        when(sessionMapper.selectById(88L)).thenReturn(completed);

        assertThatThrownBy(() -> service.rescheduleSession("88", new SessionRescheduleRequest(
                "A102", DAY, LocalTime.of(14, 0), LocalTime.of(15, 0), "换教室"), "admin"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("SESSION_NOT_RESCHEDULABLE"));
        verify(sessionRescheduleMapper, never()).insert(any(SessionRescheduleEntity.class));
    }

    @Test
    void assignTeacherRejectsInactiveTeacher() {
        when(planMapper.selectById(1L)).thenReturn(plan(1L, 1001L, 4001L));
        when(itemMapper.selectById(10L)).thenReturn(lesson(10L, 4001L));
        TeacherEntity inactive = new TeacherEntity();
        inactive.setId(2001L);
        inactive.setStatus("INACTIVE");
        when(teacherMapper.selectById(2001L)).thenReturn(inactive);

        assertThatThrownBy(() -> service.assignTeacher(new TeacherAssignmentRequest("1", "10", "2001")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(ex.getMessage()).contains("在职"));
    }

    @Test
    void unreviewedAiLessonCannotBeAssignedOrScheduled() {
        CourseOutlineItemEntity unreviewed = lesson(10L, 4001L);
        unreviewed.setAiReviewed(false);
        when(planMapper.selectById(1L)).thenReturn(plan(1L, 1001L, 4001L));
        when(itemMapper.selectById(10L)).thenReturn(unreviewed);

        assertThatThrownBy(() -> service.assignTeacher(new TeacherAssignmentRequest("1", "10", "2001")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(ex.getMessage()).contains("未核对 AI 课题"));
        assertThatThrownBy(() -> service.createSession(sessionRequest(LocalTime.of(9, 0), LocalTime.of(10, 0))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(ex.getMessage()).contains("未核对 AI 课题"));
        verify(sessionMapper, never()).insert(any(SessionEntity.class));
    }

    @Test
    void switchingBackToArchivedVersionRestoresSamePlan() {
        when(classMapper.selectById(1001L)).thenReturn(new ClassEntity());
        when(versionMapper.selectById(4001L)).thenReturn(publishedVersion(4001L));
        TrainingPlanEntity active = plan(8L, 1001L, 4002L);
        TrainingPlanEntity archivedOriginal = plan(7L, 1001L, 4001L);
        archivedOriginal.setStatus("ARCHIVED");
        when(planMapper.selectOne(any())).thenReturn(active, archivedOriginal);

        TrainingPlanView view = service.createTrainingPlan(new TrainingPlanRequest("1001", "4001", "恢复旧版计划"));

        assertThat("ARCHIVED").isEqualTo(active.getStatus());
        assertThat(view.trainingPlanId()).isEqualTo("7");
        assertThat(view.status()).isEqualTo("ACTIVE");
        assertThat(view.courseVersionId()).isEqualTo("4001");
        verify(planMapper, never()).insert(any(TrainingPlanEntity.class));
    }

    @Test
    void foreignKeyErrorIsNotReportedAsSessionConflict() {
        when(planMapper.selectById(1L)).thenReturn(plan(1L, 1001L, 4001L));
        when(itemMapper.selectById(10L)).thenReturn(lesson(10L, 4001L));
        when(assignmentMapper.selectCount(any())).thenReturn(1L);
        when(sessionMapper.selectList(any())).thenReturn(List.of());
        when(sessionMapper.insert(any(SessionEntity.class))).thenThrow(
                new DataIntegrityViolationException("fk error", new java.sql.SQLException("fk", "23000", 1452)));

        assertThatThrownBy(() -> service.createSession(sessionRequest(LocalTime.of(9, 0), LocalTime.of(10, 0))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("VALIDATION_ERROR");
                });
    }

    @Test
    void createSessionAcquiresPessimisticLockBeforeConflictCheck() {
        when(planMapper.selectById(1L)).thenReturn(plan(1L, 1001L, 4001L));
        when(itemMapper.selectById(10L)).thenReturn(lesson(10L, 4001L));
        when(assignmentMapper.selectCount(any())).thenReturn(1L);
        when(sessionMapper.selectList(any())).thenReturn(List.of());
        doAnswer(invocation -> {
            invocation.getArgument(0, SessionEntity.class).setId(1L);
            return 1;
        }).when(sessionMapper).insert(any(SessionEntity.class));

        service.createSession(sessionRequest(LocalTime.of(9, 0), LocalTime.of(10, 0)));

        InOrder order = inOrder(classMapper, sessionMapper);
        order.verify(classMapper).selectList(any());
        order.verify(sessionMapper).selectList(any());
    }

    @Test
    void rescheduleSessionAcquiresPessimisticLockBeforeConflictCheck() {
        SessionEntity scheduled = session(88L, 1001L, 2001L, "A101",
                LocalTime.of(9, 0), LocalTime.of(10, 0));
        when(sessionMapper.selectById(88L)).thenReturn(scheduled);
        when(sessionMapper.selectList(any())).thenReturn(List.of());
        SessionView rescheduled = service.rescheduleSession("88", new SessionRescheduleRequest(
                "A102", DAY, LocalTime.of(14, 0), LocalTime.of(15, 0), "教师临时请假"), "admin");

        assertThat(rescheduled.classroom()).isEqualTo("A102");
        InOrder order = inOrder(classMapper, sessionMapper);
        order.verify(classMapper).selectList(any());
        order.verify(sessionMapper).selectList(any());
    }

    @Test
    void rescheduleKeepsOriginalTimeClassroomAndReason() {
        SessionEntity scheduled = session(88L, 1001L, 2001L, "A101",
                LocalTime.of(9, 0), LocalTime.of(10, 0));
        when(sessionMapper.selectById(88L)).thenReturn(scheduled);
        when(sessionMapper.selectList(any())).thenReturn(List.of());

        service.rescheduleSession("88", new SessionRescheduleRequest(
                "A102", DAY, LocalTime.of(14, 0), LocalTime.of(15, 0), "教师临时请假"), "admin");

        ArgumentCaptor<SessionRescheduleEntity> captor = ArgumentCaptor.forClass(SessionRescheduleEntity.class);
        verify(sessionRescheduleMapper).insert(captor.capture());
        SessionRescheduleEntity record = captor.getValue();
        assertThat(record.getSessionId()).isEqualTo(88L);
        assertThat(record.getOldClassroom()).isEqualTo("A101");
        assertThat(record.getOldStartTime()).isEqualTo(LocalTime.of(9, 0));
        assertThat(record.getOldEndTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(record.getNewClassroom()).isEqualTo("A102");
        assertThat(record.getNewSessionDate()).isEqualTo(DAY);
        assertThat(record.getNewStartTime()).isEqualTo(LocalTime.of(14, 0));
        assertThat(record.getReason()).isEqualTo("教师临时请假");
        assertThat(record.getOperator()).isEqualTo("admin");
    }

    private static SessionRequest sessionRequest(LocalTime start, LocalTime end) {
        return new SessionRequest("1", "10", "2001", "A101", DAY, start, end);
    }

    private static TrainingPlanEntity plan(Long id, Long classId, Long versionId) {
        TrainingPlanEntity entity = new TrainingPlanEntity();
        entity.setId(id);
        entity.setClassId(classId);
        entity.setCourseVersionId(versionId);
        entity.setName("培养计划");
        entity.setStatus("ACTIVE");
        return entity;
    }

    private static CourseVersionEntity publishedVersion(Long id) {
        CourseVersionEntity entity = new CourseVersionEntity();
        entity.setId(id);
        entity.setVersionCode(String.valueOf(id));
        entity.setName("课程版本");
        entity.setStatus("PUBLISHED");
        entity.setPublishedAt(LocalDateTime.now());
        return entity;
    }

    private static CourseOutlineItemEntity lesson(Long id, Long versionId) {
        CourseOutlineItemEntity entity = new CourseOutlineItemEntity();
        entity.setId(id);
        entity.setCourseVersionId(versionId);
        entity.setLevel("LESSON");
        entity.setName("课题一");
        entity.setStandardHours(4);
        entity.setStatus("ACTIVE");
        entity.setAiReviewed(true);
        return entity;
    }

    private static SessionEntity session(Long id, Long classId, Long teacherId,
            String classroom, LocalTime start, LocalTime end) {
        SessionEntity entity = new SessionEntity();
        entity.setId(id);
        entity.setClassId(classId);
        entity.setTeacherId(teacherId);
        entity.setClassroom(classroom);
        entity.setSessionDate(DAY);
        entity.setStartTime(start);
        entity.setEndTime(end);
        entity.setStatus("SCHEDULED");
        return entity;
    }
}
