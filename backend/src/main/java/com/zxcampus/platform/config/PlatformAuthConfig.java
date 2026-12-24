package com.zxcampus.platform.config;

import com.zxcampus.platform.mapper.PlatformAccountMapper;
import com.zxcampus.platform.security.PlatformSessionRefreshFilter;
import com.zxcampus.platform.security.PlatformUserDetailsService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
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
            PlatformAccountMapper accountMapper, ObjectMapper objectMapper) {
        return new PlatformSessionRefreshFilter(accountMapper, objectMapper);
    }
}
