package com.zxcampus.platform.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.CurrentUserView;
import com.zxcampus.platform.dto.LoginRequest;
import com.zxcampus.platform.dto.MenuItemView;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAuditLogService;
import com.zxcampus.platform.service.PlatformAuthService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private SecurityContextRepository securityContextRepository;

    @Mock
    private PlatformAuthService authService;

    @Mock
    private PlatformAuditLogService auditLogService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void successfulLoginSavesSessionAndReturnsCurrentUser() {
        PlatformUserPrincipal principal = new PlatformUserPrincipal(
                1L, "admin", "$2a$10$hash", "平台管理员", "ACTIVE", List.of("ADMIN"));
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
        CurrentUserView view = new CurrentUserView(
                "1", "admin", "平台管理员", List.of("ADMIN"), "ADMIN",
                List.of(new MenuItemView("1", null, "insight.batch-stats", "作业批次统计", "/insight/batch-stats", null, 10)));
        when(authenticationManager.authenticate(any())).thenReturn(authentication);
        when(authService.toCurrentUserView(principal)).thenReturn(view);

        AuthController controller = new AuthController(
                authenticationManager, securityContextRepository, authService, auditLogService);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        CurrentUserView result = controller.login(new LoginRequest("admin", "Zx@12345"), request, response);

        assertThat(result).isEqualTo(view);
        verify(securityContextRepository).saveContext(any(SecurityContext.class), eq(request), eq(response));
        verify(auditLogService).record(eq(1L), eq("admin"), eq("LOGIN_SUCCESS"), eq("ACCOUNT"),
                eq("1"), eq("SUCCESS"), eq("role=ADMIN"));
        assertThat(request.getSession(false)).isNotNull();
    }

    @Test
    void wrongPasswordReturnsUnauthorizedBusinessError() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad credentials"));
        AuthController controller = new AuthController(
                authenticationManager, securityContextRepository, authService, auditLogService);

        assertThatThrownBy(() -> controller.login(
                new LoginRequest("admin", "wrong"), new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(ex.getCode()).isEqualTo("INVALID_CREDENTIALS");
                });
        verify(auditLogService).record(isNull(), eq("admin"), eq("LOGIN_FAILURE"), eq("ACCOUNT"),
                eq("admin"), eq("FAILED"), eq("BAD_CREDENTIALS"));
    }

    @Test
    void disabledAccountReturnsForbiddenBusinessError() {
        when(authenticationManager.authenticate(any())).thenThrow(new DisabledException("disabled"));
        AuthController controller = new AuthController(
                authenticationManager, securityContextRepository, authService, auditLogService);

        assertThatThrownBy(() -> controller.login(
                new LoginRequest("teacher", "Zx@12345"), new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("ACCOUNT_DISABLED");
                });
        verify(auditLogService).record(isNull(), eq("teacher"), eq("LOGIN_FAILURE"), eq("ACCOUNT"),
                eq("teacher"), eq("FAILED"), eq("ACCOUNT_DISABLED"));
    }

    @Test
    void currentUserComesFromAuthenticatedPrincipal() {
        PlatformUserPrincipal principal = new PlatformUserPrincipal(
                2L, "teacher", "$2a$10$hash", "示例教师", "ACTIVE", List.of("TEACHER"));
        CurrentUserView view = new CurrentUserView("2", "teacher", "示例教师", List.of("TEACHER"), "TEACHER", List.of());
        when(authService.toCurrentUserView(principal)).thenReturn(view);
        AuthController controller = new AuthController(
                authenticationManager, securityContextRepository, authService, auditLogService);

        assertThat(controller.me(principal)).isEqualTo(view);
    }
}
