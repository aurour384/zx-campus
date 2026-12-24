package com.zxcampus.platform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.mapper.PlatformScopeMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlatformAccessServiceTest {

    @Mock
    private PlatformScopeMapper scopeMapper;

    @InjectMocks
    private PlatformAccessService accessService;

    @Test
    void adminActiveRoleSeesAllClasses() {
        when(scopeMapper.findAllActiveClassIds()).thenReturn(List.of(1001L, 1002L));
        PlatformClassScope scope = accessService.classScope(principal(List.of("ADMIN"), "ADMIN"));

        assertThat(scope.allClasses()).isTrue();
        assertThat(scope.covers(9999L)).isTrue();
        assertThat(accessService.isAdmin(principal(List.of("ADMIN"), "ADMIN"))).isTrue();
    }

    @Test
    void teacherScopeUsesHeadTeacherRuleAndActiveRoleOnly() {
        PlatformUserPrincipal principal = principal(List.of("ADMIN", "TEACHER"), "TEACHER");
        when(scopeMapper.findTeacherClassIds("1")).thenReturn(List.of(1001L));

        PlatformClassScope scope = accessService.classScope(principal);

        assertThat(scope.allClasses()).isFalse();
        assertThat(scope.classIds()).containsExactly(1001L);
        assertThat(scope.covers(1002L)).isFalse();
        assertThat(accessService.isAdmin(principal)).isFalse();
        verify(scopeMapper, never()).findAllActiveClassIds();
    }

    @Test
    void studentScopeUsesOwnClass() {
        PlatformUserPrincipal principal = principal(List.of("STUDENT"), "STUDENT");
        when(scopeMapper.findStudentClassId("1")).thenReturn(1001L);

        PlatformClassScope scope = accessService.classScope(principal);

        assertThat(scope.classIds()).containsExactly(1001L);
        assertThat(accessService.isStudent(principal)).isTrue();
    }

    @Test
    void classAccessOutsideScopeIsForbidden() {
        PlatformUserPrincipal principal = principal(List.of("TEACHER"), "TEACHER");
        when(scopeMapper.findTeacherClassIds("1")).thenReturn(List.of(1001L));

        assertThatThrownBy(() -> accessService.requireClassAccess(principal, 1002L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(403);
                    assertThat(ex.getCode()).isEqualTo("NOT_CLASS_SCOPE");
                });
    }

    @Test
    void missingOrForeignSessionIsRejected() {
        when(scopeMapper.countSessionForClass(5001L, 1001L)).thenReturn(0);

        assertThatThrownBy(() -> accessService.requireSessionForClass(5001L, 1001L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(404);
                    assertThat(ex.getCode()).isEqualTo("SESSION_NOT_FOUND");
                });
    }

    @Test
    void nonAdminCannotCallAdminOnlyOperations() {
        PlatformUserPrincipal principal = principal(List.of("TEACHER"), "TEACHER");

        assertThatThrownBy(() -> accessService.requireAdmin(principal))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus().value()).isEqualTo(403));
    }

    private static PlatformUserPrincipal principal(List<String> roles, String activeRole) {
        return new PlatformUserPrincipal(1L, "admin", "hash", "测试账号", "ACTIVE", roles, activeRole);
    }
}
