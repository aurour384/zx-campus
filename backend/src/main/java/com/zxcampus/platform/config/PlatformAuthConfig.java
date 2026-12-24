package com.zxcampus.platform.config;

import com.zxcampus.platform.mapper.PlatformAccountMapper;
import com.zxcampus.platform.security.PlatformSessionRefreshFilter;
import com.zxcampus.platform.security.PlatformUserDetailsService;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class PlatformAuthConfig {

    @Bean
    public AuthenticationManager authenticationManager(
            PlatformUserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    public PlatformSessionRefreshFilter platformSessionRefreshFilter(
            PlatformAccountMapper accountMapper,
            ObjectMapper objectMapper,
            SecurityContextRepository securityContextRepository) {
        return new PlatformSessionRefreshFilter(accountMapper, objectMapper, securityContextRepository);
    }

    /** 关闭 Servlet 自动注册，由 SecurityFilterChain 在 AuthorizationFilter 前显式调用。 */
    @Bean
    public FilterRegistrationBean<PlatformSessionRefreshFilter> platformSessionRefreshFilterRegistration(
            PlatformSessionRefreshFilter filter) {
        FilterRegistrationBean<PlatformSessionRefreshFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
