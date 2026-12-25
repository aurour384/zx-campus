package com.zxcampus.common.security;

import tools.jackson.databind.ObjectMapper;
import com.zxcampus.common.api.ApiError;
import com.zxcampus.common.api.TraceIdFilter;
import com.zxcampus.platform.security.PlatformSessionRefreshFilter;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;

/**
 * 公共认证授权骨架：服务端 Session + CSRF + BCrypt。
 * 具体账号、角色与班级数据范围由 platform 模块（丁02）接入，本配置只提供安全基线与统一错误响应。
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final ObjectMapper objectMapper;

    public SecurityConfig(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityContextRepository securityContextRepository,
            ObjectProvider<PlatformSessionRefreshFilter> refreshFilterProvider) throws Exception {
        refreshFilterProvider.ifAvailable(filter ->
                http.addFilterAfter(filter, SecurityContextHolderFilter.class));
        return http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
                .securityContext(context -> context.securityContextRepository(securityContextRepository))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/v1/health", "/api/v1/csrf", "/api/v1/auth/login",
                                "/error", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                        .permitAll()
                        // 教师工作台只读班级与名册：放行教师/管理员，具体可见范围由 AcademicScopeService 复用丁02 平台班级范围过滤
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/academic/classes",
                                "/api/v1/academic/classes/*/roster")
                        .hasAnyRole("ADMIN", "TEACHER")
                        // 甲05 老师查收下发资料：放行教师/管理员，具体班级范围由 AcademicResourceService 校验
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/academic/resources/deliveries",
                                "/api/v1/academic/resources/deliveries/*")
                        .hasAnyRole("ADMIN", "TEACHER")
                        // D2：教务管理写入口与账号/角色/菜单配置只允许当前活动角色为 ADMIN；
                        // 各业务模块的对象归属和班级范围仍由 platform 数据范围服务及业务域校验。
                        .requestMatchers(
                                "/api/v1/academic/**",
                                "/api/v1/platform/accounts/**",
                                "/api/v1/platform/roles/**",
                                "/api/v1/platform/menus",
                                "/api/v1/platform/audit-logs")
                        .hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(jsonEntryPoint(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "未登录或会话已失效"))
                        .accessDeniedHandler(jsonAccessDenied(HttpStatus.FORBIDDEN, "FORBIDDEN", "无权执行该操作")))
                .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    private AuthenticationEntryPoint jsonEntryPoint(HttpStatus status, String code, String message) {
        return (request, response, exception) -> writeError(response, status, code, message);
    }

    private AccessDeniedHandler jsonAccessDenied(HttpStatus status, String code, String message) {
        return (request, response, exception) -> writeError(response, status, code, message);
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String code, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), new ApiError(code, message, MDC.get(TraceIdFilter.MDC_KEY)));
    }
}
