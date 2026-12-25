package com.zxcampus.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.academic.controller.AcademicDirectoryController;
import com.zxcampus.academic.service.AcademicDirectoryService;
import com.zxcampus.academic.service.AcademicHandoverService;
import com.zxcampus.academic.service.AcademicScopeService;
import com.zxcampus.platform.entity.PlatformAccount;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import com.zxcampus.platform.security.PlatformSessionRefreshFilter;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 回归：旧会话撤掉 ADMIN 后，必须在授权前刷新权限，不能继续访问教务管理接口。 */
@WebMvcTest(AcademicDirectoryController.class)
@Import({SecurityConfig.class, PlatformSessionRefreshFilter.class, SecurityRevocationAccessTest.FilterConfig.class})
class SecurityRevocationAccessTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PlatformAccountMapper accountMapper;

    @MockitoBean
    private AcademicDirectoryService academicDirectoryService;

    @MockitoBean
    private AcademicScopeService academicScopeService;

    @MockitoBean
    private AcademicHandoverService academicHandoverService;

    @Test
    void revokedAdminSessionCannotAccessAcademicManagement() throws Exception {
        PlatformAccount account = new PlatformAccount();
        account.setId(1L);
        account.setUsername("admin");
        account.setPasswordHash("hash");
        account.setDisplayName("平台管理员");
        account.setStatus("ACTIVE");
        when(accountMapper.findByUsername("admin")).thenReturn(account);
        when(accountMapper.findRoleCodes(1L)).thenReturn(List.of("TEACHER"));

        PlatformUserPrincipal staleAdmin = new PlatformUserPrincipal(
                1L, "admin", "hash", "平台管理员", "ACTIVE", List.of("ADMIN"), "ADMIN");
        Authentication staleAuthentication = UsernamePasswordAuthenticationToken.authenticated(
                staleAdmin, null, staleAdmin.getAuthorities());
        SecurityContext staleContext = SecurityContextHolder.createEmptyContext();
        staleContext.setAuthentication(staleAuthentication);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, staleContext);

        var result = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .get("/api/v1/academic/teachers")
                                .session(session))
                .andReturn();

        verify(accountMapper).findByUsername("admin");
        assertThat(result.getResponse().getStatus()).isEqualTo(403);
    }

    @TestConfiguration
    static class FilterConfig {
        @Bean
        FilterRegistrationBean<PlatformSessionRefreshFilter> filterRegistration(PlatformSessionRefreshFilter filter) {
            FilterRegistrationBean<PlatformSessionRefreshFilter> registration = new FilterRegistrationBean<>(filter);
            registration.setEnabled(false);
            return registration;
        }
    }
}
