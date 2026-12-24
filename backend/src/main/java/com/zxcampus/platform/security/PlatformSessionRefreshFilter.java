package com.zxcampus.platform.security;

import com.zxcampus.common.api.ApiError;
import com.zxcampus.common.api.TraceIdFilter;
import com.zxcampus.platform.entity.PlatformAccount;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * 每次请求按库内账号重新核对状态与角色：角色分配/撤销即时生效，停用账号立即失效。
 * 只使用当前活动角色，不把同一账号其他角色的权限拼接进来。
 */
public class PlatformSessionRefreshFilter extends OncePerRequestFilter {

    private final PlatformAccountMapper accountMapper;
    private final ObjectMapper objectMapper;
    private final SecurityContextRepository securityContextRepository;

    public PlatformSessionRefreshFilter(
            PlatformAccountMapper accountMapper,
            ObjectMapper objectMapper,
            SecurityContextRepository securityContextRepository) {
        this.accountMapper = accountMapper;
        this.objectMapper = objectMapper;
        this.securityContextRepository = securityContextRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof PlatformUserPrincipal current) {
            PlatformAccount account = accountMapper.findByUsername(current.getUsername());
            if (account == null || !"ACTIVE".equals(account.getStatus())) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                objectMapper.writeValue(
                        response.getWriter(),
                        new ApiError("UNAUTHORIZED", "账号已停用或会话已失效", MDC.get(TraceIdFilter.MDC_KEY)));
                return;
            }
            List<String> roleCodes = accountMapper.findRoleCodes(account.getId());
            PlatformUserPrincipal refreshed = new PlatformUserPrincipal(
                    account.getId(),
                    account.getUsername(),
                    account.getPasswordHash(),
                    account.getDisplayName(),
                    account.getStatus(),
                    roleCodes,
                    current.getActiveRoleCode());
            Authentication replaced = UsernamePasswordAuthenticationToken.authenticated(
                    refreshed, null, refreshed.getAuthorities());
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(replaced);
            SecurityContextHolder.setContext(context);
            // 回写刷新后的权限，避免安全过滤链后续继续使用 session 中的旧角色。
            securityContextRepository.saveContext(context, request, response);
        }
        chain.doFilter(request, response);
    }
}
