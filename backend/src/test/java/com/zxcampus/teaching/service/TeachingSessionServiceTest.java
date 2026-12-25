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
import com.zxcampus.teaching.dto.ProgressConfirmRequest;
import com.zxcampus.teaching.dto.SessionRecordCorrectionRequest;
import com.zxcampus.teaching.dto.SessionRecordRequest;
import com.zxcampus.teaching.entity.CourseStudentProgressEntity;
import com.zxcampus.teaching.entity.SessionRecordEntity;
import com.zxcampus.teaching.entity.SessionStudentStatusEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.CourseStudentProgressMapper;
import com.zxcampus.teaching.mapper.SessionRecordMapper;
import com.zxcampus.teaching.mapper.SessionStudentStatusMapper;
import com.zxcampus.teaching.support.ChangeLogWriter;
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
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TeachingSessionServiceTest {

    @Mock
    private SessionRecordMapper sessionRecordMapper;

    @Mock
    private SessionStudentStatusMapper studentStatusMapper;

    @Mock
    private CourseStudentProgressMapper progressMapper;

    @Mock
    private AcademicLookupMapper academicLookup;

    @Mock
    private TeachingAccess access;

    @Mock
    private ChangeLogWriter changeLogWriter;

    private TeachingSessionService service;

    private final PlatformUserPrincipal teacher = new PlatformUserPrincipal(
            2001L, "teacher", "hash", "张豪", "ACTIVE", List.of("TEACHER"));

    @BeforeEach
    void setUp() {
        TeachingEntityMetadata.init(SessionRecordEntity.class, SessionStudentStatusEntity.class,
                CourseStudentProgressEntity.class);
        service = new TeachingSessionService(sessionRecordMapper, studentStatusMapper, progressMapper,
                academicLookup, access, changeLogWriter);
        when(access.requireTeacher(any())).thenReturn(2001L);
        when(access.isAdmin(any())).thenReturn(false);
        when(access.isStudent(any())).thenReturn(false);
    }

    @Test
    void duplicateSessionRecordGets409() {
        when(academicLookup.countClass(1001L)).thenReturn(1L);
        when(sessionRecordMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.record(teacher, "5001", recordRequest()))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("SESSION_RECORD_EXISTS");
                });
        verify(sessionRecordMapper, never()).insert(any(SessionRecordEntity.class));
    }

    @Test
    void savingActualSessionKeepsPlannedSnapshotSeparately() {
        when(academicLookup.countClass(1001L)).thenReturn(1L);
        when(academicLookup.findClassCourseVersionId(1001L)).thenReturn(4001L);
        when(sessionRecordMapper.insert(any(SessionRecordEntity.class))).thenAnswer(invocation -> {
            SessionRecordEntity entity = invocation.getArgument(0);
            entity.setId(7001L);
            return 1;
        });

        var view = service.record(teacher, "5001", recordRequest());

        assertThat(view.sessionId()).isEqualTo("5001");
        assertThat(view.plannedContent()).isEqualTo("计划：需求分析");
        assertThat(view.actualContent()).isEqualTo("实际：完成需求分析并演示原型");
        assertThat(view.actualStartAt()).isNotNull();
        assertThat(view.status()).isEqualTo("RECORDED");
    }

    @Test
    void correctionRequiresOwnRecordAndWritesTraceableLog() {
        SessionRecordEntity record = sampleRecord();
        when(sessionRecordMapper.selectById(7001L)).thenReturn(record);
        when(sessionRecordMapper.update(any(), any())).thenReturn(1);

        var view = service.correct(teacher, "7001", new SessionRecordCorrectionRequest(
                "2026-12-24T09:05:00+08:00", null, "实际：补充异常流程", null, "学生提问后补讲异常流程"));

        assertThat(view).isNotNull();
        verify(changeLogWriter).write(eq("TEACHING_SESSION"), eq(7001L), eq("actual_start_at"),
                any(), any(), eq("学生提问后补讲异常流程"), eq(2001L));
        verify(changeLogWriter).write(eq("TEACHING_SESSION"), eq(7001L), eq("actual_content"),
                any(), any(), eq("学生提问后补讲异常流程"), eq(2001L));
    }

    @Test
    void teacherCannotCorrectSomeoneElsesRecord() {
        SessionRecordEntity record = sampleRecord();
        record.setTeacherId(2002L);
        when(sessionRecordMapper.selectById(7001L)).thenReturn(record);

        assertThatThrownBy(() -> service.correct(teacher, "7001",
                new SessionRecordCorrectionRequest(null, null, "内容", null, "原因")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("NOT_RECORD_OWNER");
                });
    }

    @Test
    void confirmingOneStudentSessionCompletionDoesNotTouchCourseProgress() {
        SessionRecordEntity record = sampleRecord();
        when(sessionRecordMapper.selectById(7001L)).thenReturn(record);
        when(academicLookup.findStudentClassId(3001L)).thenReturn(1001L);
        when(academicLookup.findStudentName(3001L)).thenReturn("陈思宁");
        when(studentStatusMapper.selectOne(any())).thenReturn(null);
        when(studentStatusMapper.insert(any(SessionStudentStatusEntity.class))).thenAnswer(invocation -> {
            SessionStudentStatusEntity entity = invocation.getArgument(0);
            entity.setId(8001L);
            return 1;
        });

        var view = service.confirmSessionStudent(teacher, "7001", "3001");

        assertThat(view.completed()).isTrue();
        verify(studentStatusMapper).insert(any(SessionStudentStatusEntity.class));
        verify(progressMapper, never()).insert(any(CourseStudentProgressEntity.class));
        verify(progressMapper, never()).updateById(any(CourseStudentProgressEntity.class));
    }

    @Test
    void changingLearnedConclusionRequiresReason() {
        when(academicLookup.findStudentClassId(3001L)).thenReturn(1001L);
        when(academicLookup.findClassCourseVersionId(1001L)).thenReturn(4001L);
        CourseStudentProgressEntity progress = new CourseStudentProgressEntity();
        progress.setId(9001L);
        progress.setClassId(1001L);
        progress.setCourseVersionId(4001L);
        progress.setStudentId(3001L);
        progress.setLearnedFlag(true);
        progress.setUpdatedAt(LocalDateTime.now());
        when(progressMapper.selectOne(any())).thenReturn(progress);

        assertThatThrownBy(() -> service.confirmProgress(teacher, "3001",
                new ProgressConfirmRequest(null, null, null, false, " ")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("REASON_REQUIRED");
                });
        verify(progressMapper, never()).updateById(any(CourseStudentProgressEntity.class));
    }

    @Test
    void teacherExplicitlyConfirmingLearnedWritesProgress() {
        when(academicLookup.findStudentClassId(3001L)).thenReturn(1001L);
        when(academicLookup.findClassCourseVersionId(1001L)).thenReturn(4001L);
        when(progressMapper.selectOne(any())).thenReturn(null);
        when(progressMapper.insert(any(CourseStudentProgressEntity.class))).thenReturn(1);

        var view = service.confirmProgress(teacher, "3001",
                new ProgressConfirmRequest("1001", "4001", null, true, null));

        assertThat(view.learned()).isTrue();
        assertThat(view.confirmedBy()).isEqualTo("2001");
        verify(progressMapper).insert(any(CourseStudentProgressEntity.class));
    }

    @Test
    void otherClassTeacherCannotConfirmProgress() {
        when(academicLookup.findStudentClassId(3001L)).thenReturn(1001L);
        org.mockito.Mockito.doThrow(TeachingAccess.forbidden("NOT_CLASS_TEACHER", "无权操作其他班级"))
                .when(access).requireClassTeacher(any(PlatformUserPrincipal.class), anyLong());

        assertThatThrownBy(() -> service.confirmProgress(teacher, "3001",
                new ProgressConfirmRequest(null, null, null, true, null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("NOT_CLASS_TEACHER");
                });
        verify(progressMapper, never()).insert(any(CourseStudentProgressEntity.class));
    }

    private static SessionRecordRequest recordRequest() {
        return new SessionRecordRequest(
                "1001", "4001",
                "2026-12-24T09:00:00+08:00", "2026-12-24T11:00:00+08:00", "计划：需求分析",
                "2026-12-24T09:10:00+08:00", "2026-12-24T11:05:00+08:00",
                "实际：完成需求分析并演示原型", null);
    }

    private static SessionRecordEntity sampleRecord() {
        LocalDateTime actualStart = LocalDateTime.of(2026, 12, 24, 1, 0);
        LocalDateTime actualEnd = actualStart.plusHours(2);
        SessionRecordEntity record = new SessionRecordEntity();
        record.setId(7001L);
        record.setSessionId(5001L);
        record.setClassId(1001L);
        record.setCourseVersionId(4001L);
        record.setTeacherId(2001L);
        record.setPlannedStartAt(actualStart);
        record.setPlannedEndAt(actualEnd);
        record.setPlannedContent("计划：需求分析");
        record.setActualStartAt(actualStart);
        record.setActualEndAt(actualEnd);
        record.setActualContent("实际：完成需求分析");
        record.setStatus("RECORDED");
        record.setVersion(0);
        record.setCreatedAt(actualStart);
        return record;
    }
}
