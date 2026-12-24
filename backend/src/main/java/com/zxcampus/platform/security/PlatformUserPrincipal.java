package com.zxcampus.platform.security;

import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * 当前登录账号。账号可拥有多个角色，但一次操作只使用当前活动角色的权限和范围。
 * getRoleCodes() 返回活动角色（供各业务域做权限判断），getAllRoleCodes() 返回可切换的全部角色。
 */
public final class PlatformUserPrincipal implements UserDetails {

    private final Long accountId;
    private final String username;
    private final String passwordHash;
    private final String displayName;
    private final String status;
    private final List<String> allRoleCodes;
    private final String activeRoleCode;

    /** 兼容既有测试/调用方：未指定时默认取第一个角色为活动角色。 */
    public PlatformUserPrincipal(
            Long accountId,
            String username,
            String passwordHash,
            String displayName,
            String status,
            List<String> roleCodes) {
        this(accountId, username, passwordHash, displayName, status, roleCodes, null);
    }

    public PlatformUserPrincipal(
            Long accountId,
            String username,
            String passwordHash,
            String displayName,
            String status,
            List<String> roleCodes,
            String activeRoleCode) {
        this.accountId = accountId;
        this.username = username;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.status = status;
        this.allRoleCodes = List.copyOf(roleCodes);
        this.activeRoleCode = activeRoleCode != null && this.allRoleCodes.contains(activeRoleCode)
                ? activeRoleCode
                : (this.allRoleCodes.isEmpty() ? null : this.allRoleCodes.get(0));
    }

    public Long getAccountId() {
        return accountId;
    }

    public String getDisplayName() {
        return displayName;
    }

    /** 当前活动角色；各业务域只拿它做本次操作授权。 */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return getRoleCodes().stream()
                .map(code -> new SimpleGrantedAuthority("ROLE_" + code))
                .toList();
    }

    /** 兼容各业务域已有调用：只返回当前活动角色，不拼接其他角色的权限。 */
    public List<String> getRoleCodes() {
        return activeRoleCode == null ? List.of() : List.of(activeRoleCode);
    }

    public List<String> getAllRoleCodes() {
        return allRoleCodes;
    }

    public String getActiveRoleCode() {
        return activeRoleCode;
    }

    public PlatformUserPrincipal withActiveRole(String roleCode) {
        return new PlatformUserPrincipal(
                accountId, username, passwordHash, displayName, status, allRoleCodes, roleCode);
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isEnabled() {
        return "ACTIVE".equals(status);
    }
}
