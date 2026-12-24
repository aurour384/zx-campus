package com.zxcampus.platform.controller;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.CurrentUserView;
import com.zxcampus.platform.dto.LoginRequest;
import com.zxcampus.platform.dto.SwitchRoleRequest;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "platform-认证", description = "丁02 · G01/G02 登录、退出与当前身份")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final PlatformAuthService authService;

    public AuthController(
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository,
            PlatformAuthService authService) {
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(summary = "账号密码登录，成功后返回当前身份与可见菜单")
    public CurrentUserView login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.username().trim(), request.password()));
        } catch (DisabledException ex) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", "账号已停用");
        } catch (AuthenticationException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "账号或密码错误");
        }

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        httpRequest.getSession(true);
        httpRequest.changeSessionId();
        securityContextRepository.saveContext(context, httpRequest, httpResponse);

        PlatformUserPrincipal principal = (PlatformUserPrincipal) authentication.getPrincipal();
        return authService.toCurrentUserView(principal);
    }

    @PostMapping("/logout")
    @Operation(summary = "退出登录并使当前会话失效")
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest) {
        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    @Operation(summary = "当前登录身份、角色与可见菜单")
    public CurrentUserView me(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return authService.toCurrentUserView(principal);
    }

    @PostMapping("/switch-role")
    @Operation(summary = "在本人已分配角色之间切换，只使用该角色的操作权与数据范围")
    public CurrentUserView switchRole(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody SwitchRoleRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        String roleCode = request.roleCode().trim();
        if (!principal.getAllRoleCodes().contains(roleCode)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_NOT_ASSIGNED", "当前账号未分配该角色");
        }
        PlatformUserPrincipal switched = principal.withActiveRole(roleCode);
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                switched, null, switched.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        httpRequest.getSession(true);
        httpRequest.changeSessionId();
        securityContextRepository.saveContext(context, httpRequest, httpResponse);
        return authService.toCurrentUserView(switched);
    }
}
