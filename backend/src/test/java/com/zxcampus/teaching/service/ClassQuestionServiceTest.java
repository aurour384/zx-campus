package com.zxcampus.teaching.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.ClassQuestionRequest;
import com.zxcampus.teaching.dto.QuestionFollowupRequest;
import com.zxcampus.teaching.entity.ClassQuestionEntity;
import com.zxcampus.teaching.entity.QuestionFollowupEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.ClassQuestionMapper;
import com.zxcampus.teaching.mapper.QuestionFollowupMapper;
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
class ClassQuestionServiceTest {

    @Mock
    private ClassQuestionMapper questionMapper;

    @Mock
    private QuestionFollowupMapper followupMapper;

    @Mock
    private AcademicLookupMapper academicLookup;

    @Mock
    private TeachingAccess access;

    private ClassQuestionService service;

    private final PlatformUserPrincipal student = new PlatformUserPrincipal(
            3001L, "student", "hash", "陈思宁", "ACTIVE", List.of("STUDENT"));
    private final PlatformUserPrincipal teacher = new PlatformUserPrincipal(
            2001L, "teacher", "hash", "张豪", "ACTIVE", List.of("TEACHER"));

    @BeforeEach
    void setUp() {
        TeachingEntityMetadata.init(ClassQuestionEntity.class, QuestionFollowupEntity.class);
        service = new ClassQuestionService(questionMapper, followupMapper, academicLookup, access);
        when(access.requireStudent(any())).thenReturn(new TeachingAccess.StudentIdentity(3001L, 1001L));
        when(access.isStudent(any())).thenReturn(true);
        when(access.isAdmin(any())).thenReturn(false);
        when(access.requireTeacher(any())).thenReturn(2001L);
        when(academicLookup.findClassName(1001L)).thenReturn("软件1班");
        when(academicLookup.findStudentName(3001L)).thenReturn("陈思宁");
        when(academicLookup.findTeacherName(2001L)).thenReturn("张豪");
        when(followupMapper.selectList(any())).thenReturn(List.of());
    }

    @Test
    void askingOnOtherClassSessionIsRejectedBeforeInsert() {
        when(academicLookup.findSessionClassId(5002L)).thenReturn(1002L);

        assertThatThrownBy(() -> service.ask(student,
                new ClassQuestionRequest(null, "5002", "事务隔离", "为什么可重复读下仍会幻读")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("SESSION_NOT_IN_CLASS");
                });
        verify(questionMapper, never()).insert(any(ClassQuestionEntity.class));
    }

    @Test
    void unknownExplicitCourseVersionIsRejected() {
        assertThatThrownBy(() -> service.ask(student,
                new ClassQuestionRequest("4999", null, "事务", "课程版本不存在")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("COURSE_VERSION_NOT_FOUND");
                });
        verify(questionMapper, never()).insert(any(ClassQuestionEntity.class));
    }

    @Test
    void questionKeepsCourseAndSessionForLessonPreparationAndDoesNotDependOnEvaluation() {
        when(academicLookup.findSessionClassId(5001L)).thenReturn(1001L);
        when(academicLookup.findSessionCourseVersionId(5001L)).thenReturn(4001L);
        when(questionMapper.insert(any(ClassQuestionEntity.class))).thenAnswer(invocation -> {
            ClassQuestionEntity entity = invocation.getArgument(0);
            entity.setId(9101L);
            return 1;
        });

        var view = service.ask(student, new ClassQuestionRequest(null, "5001", "索引失效", "为什么复合索引没命中"));

        assertThat(view.questionId()).isEqualTo("9101");
        assertThat(view.studentId()).isEqualTo("3001");
        assertThat(view.classId()).isEqualTo("1001");
        assertThat(view.courseVersionId()).isEqualTo("4001");
        assertThat(view.sessionId()).isEqualTo("5001");
        assertThat(view.status()).isEqualTo("OPEN");
        assertThat(view.followups()).isEmpty();
        assertThat(view.className()).isEqualTo("软件1班");
    }

    @Test
    void teacherQueryWithoutClassIsRejected() {
        when(access.isStudent(any())).thenReturn(false);

        assertThatThrownBy(() -> service.list(teacher, null, null, null, null))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("CLASS_REQUIRED");
                });
    }

    @Test
    void otherClassTeacherCannotFollowUp() {
        ClassQuestionEntity question = question();
        when(access.isStudent(any())).thenReturn(false);
        when(questionMapper.selectById(9101L)).thenReturn(question);
        doThrow(TeachingAccess.forbidden("NOT_CLASS_TEACHER", "无权"))
                .when(access).requireClassTeacher(teacher, 1001L);

        assertThatThrownBy(() -> service.followUp(teacher, "9101", new QuestionFollowupRequest("下次课先讲索引")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("NOT_CLASS_TEACHER");
                });
        verify(followupMapper, never()).insert(any(QuestionFollowupEntity.class));
    }

    @Test
    void followUpAppendsRecordAndMarksQuestionFollowed() {
        ClassQuestionEntity question = question();
        when(access.isStudent(any())).thenReturn(false);
        when(questionMapper.selectById(9101L)).thenReturn(question);
        when(followupMapper.insert(any(QuestionFollowupEntity.class))).thenAnswer(invocation -> {
            QuestionFollowupEntity entity = invocation.getArgument(0);
            entity.setId(9201L);
            return 1;
        });
        when(questionMapper.update(any(), any())).thenAnswer(invocation -> {
            question.setStatus("FOLLOWED");
            return 1;
        });
        QuestionFollowupEntity saved = new QuestionFollowupEntity();
        saved.setId(9201L);
        saved.setQuestionId(9101L);
        saved.setTeacherId(2001L);
        saved.setContent("下次课先讲索引失效");
        saved.setCreatedAt(LocalDateTime.now());
        when(followupMapper.selectList(any())).thenReturn(List.of(saved));

        var view = service.followUp(teacher, "9101", new QuestionFollowupRequest("下次课先讲索引失效"));

        assertThat(view.status()).isEqualTo("FOLLOWED");
        assertThat(view.followups()).hasSize(1);
        assertThat(view.followups().get(0).content()).isEqualTo("下次课先讲索引失效");
        assertThat(view.followups().get(0).teacherName()).isEqualTo("张豪");
        verify(questionMapper).update(any(), any());
    }

    @Test
    void otherStudentCannotReadSomeoneElsesQuestion() {
        ClassQuestionEntity question = question();
        when(questionMapper.selectById(9101L)).thenReturn(question);
        when(access.requireStudent(any())).thenReturn(new TeachingAccess.StudentIdentity(3002L, 1001L));

        assertThatThrownBy(() -> service.detail(student, "9101"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("NOT_QUESTION_OWNER");
                });
    }

    private ClassQuestionEntity question() {
        ClassQuestionEntity question = new ClassQuestionEntity();
        question.setId(9101L);
        question.setClassId(1001L);
        question.setCourseVersionId(4001L);
        question.setSessionId(5001L);
        question.setKnowledgePoint("索引失效");
        question.setStudentId(3001L);
        question.setContent("为什么复合索引没命中");
        question.setStatus("OPEN");
        question.setCreatedAt(LocalDateTime.now());
        question.setUpdatedAt(LocalDateTime.now());
        return question;
    }
}
