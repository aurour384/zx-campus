package com.zxcampus.academic.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.academic.dto.ClassView;
import com.zxcampus.academic.dto.RosterView;
import com.zxcampus.academic.entity.ClassEntity;
import com.zxcampus.academic.entity.SessionEntity;
import com.zxcampus.academic.entity.StudentEntity;
import com.zxcampus.academic.entity.TeacherEntity;
import com.zxcampus.academic.entity.TeachingAssignmentEntity;
import com.zxcampus.academic.entity.TrainingPlanEntity;
import com.zxcampus.academic.mapper.ClassMapper;
import com.zxcampus.academic.mapper.SessionMapper;
import com.zxcampus.academic.mapper.StudentMapper;
import com.zxcampus.academic.mapper.TeacherMapper;
import com.zxcampus.academic.mapper.TeachingAssignmentMapper;
import com.zxcampus.academic.mapper.TrainingPlanMapper;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AcademicScopeServiceTest {

    @Mock private TeacherMapper teacherMapper;
    @Mock private StudentMapper studentMapper;
    @Mock private ClassMapper classMapper;
    @Mock private TrainingPlanMapper planMapper;
    @Mock private TeachingAssignmentMapper assignmentMapper;
    @Mock private SessionMapper sessionMapper;
    @Mock private AcademicDirectoryService directoryService;

    private AcademicScopeService service;

    @BeforeEach
    void setUp() {
        service = new AcademicScopeService(
                teacherMapper, studentMapper, classMapper, planMapper,
                assignmentMapper, sessionMapper, directoryService);
    }

    private static PlatformUserPrincipal principal(Long accountId, String role) {
        return new PlatformUserPrincipal(accountId, "u" + accountId, "hash", "用户", "ACTIVE", List.of(role));
    }

    private static TeacherEntity teacher(Long id, String accountId) {
        TeacherEntity teacher = new TeacherEntity();
        teacher.setId(id);
        teacher.setAccountId(accountId);
        teacher.setStatus("ACTIVE");
        return teacher;
    }

    private static TrainingPlanEntity plan(Long id, Long classId) {
        TrainingPlanEntity plan = new TrainingPlanEntity();
        plan.setId(id);
        plan.setClassId(classId);
        return plan;
    }

    @Test
    void adminIsNotRestricted() {
        PlatformUserPrincipal admin = principal(1L, "ADMIN");
        List<ClassView> all = List.of(new ClassView("1001", "C1001", "A 班", "2001", null, "ACTIVE"));
        when(directoryService.listClasses()).thenReturn(all);

        assertThat(service.visibleClassIds(admin)).isNull();
        assertThat(service.listVisibleClasses(admin)).isEqualTo(all);
    }

    @Test
    void teacherOnlySeesClassesFromAssignmentsAndSessions() {
        PlatformUserPrincipal teacher = principal(2001L, "TEACHER");
        when(teacherMapper.selectOne(any())).thenReturn(teacher(2001L, "2001"));
        TeachingAssignmentEntity assignment = new TeachingAssignmentEntity();
        assignment.setTrainingPlanId(7002L);
        assignment.setTeacherId(2001L);
        assignment.setStatus("ACTIVE");
        when(assignmentMapper.selectList(any())).thenReturn(List.of(assignment));
        when(planMapper.selectById(7002L)).thenReturn(plan(7002L, 1001L));
        SessionEntity session = new SessionEntity();
        session.setClassId(1001L);
        session.setTeacherId(2001L);
        when(sessionMapper.selectList(any())).thenReturn(List.of(session));
        when(classMapper.selectList(any())).thenReturn(List.of());

        assertThat(service.visibleClassIds(teacher)).isEqualTo(Set.of(1001L));
        assertThat(service.listVisibleClasses(teacher)).isEmpty();
        verify(classMapper).selectList(any());
    }

    @Test
    void headTeacherWithoutAssignmentCannotReadOtherClassRoster() {
        PlatformUserPrincipal teacher = principal(2002L, "TEACHER");
        when(teacherMapper.selectOne(any())).thenReturn(teacher(2002L, "2002"));
        when(assignmentMapper.selectList(any())).thenReturn(List.of());
        when(sessionMapper.selectList(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.getScopedRoster(teacher, "1001"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("CLASS_SCOPE_DENIED");
                });
    }

    @Test
    void unboundTeacherSeesNothing() {
        PlatformUserPrincipal teacher = principal(9999L, "TEACHER");
        when(teacherMapper.selectOne(any())).thenReturn(null);

        assertThat(service.visibleClassIds(teacher)).isEmpty();
        assertThat(service.listVisibleClasses(teacher)).isEmpty();
    }

    @Test
    void studentOnlySeesOwnClass() {
        PlatformUserPrincipal student = principal(3001L, "STUDENT");
        StudentEntity entity = new StudentEntity();
        entity.setId(3001L);
        entity.setAccountId("3001");
        entity.setClassId(1001L);
        entity.setStatus("ACTIVE");
        when(studentMapper.selectOne(any())).thenReturn(entity);

        assertThat(service.visibleClassIds(student)).isEqualTo(Set.of(1001L));
    }

    @Test
    void scopedRosterDelegatesForVisibleClass() {
        PlatformUserPrincipal admin = principal(1L, "ADMIN");
        RosterView roster = org.mockito.Mockito.mock(RosterView.class);
        when(directoryService.getRoster(eq("1001"))).thenReturn(roster);

        assertThat(service.getScopedRoster(admin, "1001")).isSameAs(roster);
    }
}
