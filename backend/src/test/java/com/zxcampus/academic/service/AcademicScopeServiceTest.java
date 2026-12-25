package com.zxcampus.academic.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.zxcampus.academic.dto.ClassView;
import com.zxcampus.academic.dto.RosterView;
import com.zxcampus.academic.mapper.ClassMapper;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.mapper.PlatformScopeMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAccessService;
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

    @Mock private ClassMapper classMapper;
    @Mock private AcademicDirectoryService directoryService;
    @Mock private PlatformScopeMapper scopeMapper;

    private AcademicScopeService service;

    @BeforeEach
    void setUp() {
        service = new AcademicScopeService(
                classMapper, directoryService, new PlatformAccessService(scopeMapper));
    }

    private static PlatformUserPrincipal principal(Long accountId, String role) {
        return new PlatformUserPrincipal(accountId, "u" + accountId, "hash", "用户", "ACTIVE", List.of(role));
    }

    @Test
    void adminIsNotRestricted() {
        PlatformUserPrincipal admin = principal(1L, "ADMIN");
        List<ClassView> all = List.of(new ClassView("1001", "C1001", "A 班", "2001", null, "ACTIVE"));
        when(directoryService.listClasses()).thenReturn(all);

        assertThat(service.visibleClassIds(admin)).isNull();
        assertThat(service.listVisibleClasses(admin)).isEqualTo(all);
        verify(scopeMapper, org.mockito.Mockito.times(2)).findAllActiveClassIds();
        verifyNoInteractions(classMapper);
    }

    @Test
    void teacherUsesPlatformScopeOfHeadTeacherAndActiveAssignment() {
        PlatformUserPrincipal teacher = principal(2001L, "TEACHER");
        when(scopeMapper.findTeacherClassIds("2001")).thenReturn(List.of(1001L, 1002L));
        when(classMapper.selectList(any())).thenReturn(List.of());

        assertThat(service.visibleClassIds(teacher)).isEqualTo(Set.of(1001L, 1002L));
        assertThat(service.listVisibleClasses(teacher)).isEmpty();
        verify(classMapper).selectList(any());
    }

    @Test
    void headTeacherWithoutAssignmentCanReadOwnClassRosterButNotOtherClass() {
        PlatformUserPrincipal teacher = principal(2002L, "TEACHER");
        when(scopeMapper.findTeacherClassIds("2002")).thenReturn(List.of(1002L));
        RosterView roster = org.mockito.Mockito.mock(RosterView.class);
        when(directoryService.getRoster(eq("1002"))).thenReturn(roster);

        assertThat(service.getScopedRoster(teacher, "1002")).isSameAs(roster);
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
        when(scopeMapper.findTeacherClassIds("9999")).thenReturn(List.of());

        assertThat(service.visibleClassIds(teacher)).isEmpty();
        assertThat(service.listVisibleClasses(teacher)).isEmpty();
        verifyNoInteractions(classMapper);
    }

    @Test
    void studentOnlySeesOwnClass() {
        PlatformUserPrincipal student = principal(3001L, "STUDENT");
        when(scopeMapper.findStudentClassId("3001")).thenReturn(1001L);

        assertThat(service.visibleClassIds(student)).isEqualTo(Set.of(1001L));
    }

    @Test
    void studentWithoutActiveClassSeesNothing() {
        PlatformUserPrincipal student = principal(3002L, "STUDENT");
        when(scopeMapper.findStudentClassId("3002")).thenReturn(null);

        assertThat(service.visibleClassIds(student)).isEmpty();
    }

    @Test
    void nullPrincipalSeesNothing() {
        assertThat(service.visibleClassIds(null)).isEmpty();
        assertThat(service.listVisibleClasses(null)).isEmpty();
        verifyNoInteractions(scopeMapper, classMapper, directoryService);
    }

    @Test
    void scopedRosterDelegatesForVisibleClass() {
        PlatformUserPrincipal admin = principal(1L, "ADMIN");
        RosterView roster = org.mockito.Mockito.mock(RosterView.class);
        when(directoryService.getRoster(eq("1001"))).thenReturn(roster);

        assertThat(service.getScopedRoster(admin, "1001")).isSameAs(roster);
    }
}
