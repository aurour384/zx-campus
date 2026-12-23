package com.zxcampus.platform.security;

import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * 当前登录账号。角色代码来自数据库，权限前缀统一为 ROLE_。
 */
public final class PlatformUserPrincipal implements UserDetails {

    private final Long accountId;
    private final String username;
    private final String passwordHash;
    private final String displayName;
    private final String status;
    private final List<String> roleCodes;

    public PlatformUserPrincipal(
            Long accountId,
            String username,
            String passwordHash,
            String displayName,
            String status,
            List<String> roleCodes) {
        this.accountId = accountId;
        this.username = username;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.status = status;
        this.roleCodes = List.copyOf(roleCodes);
    }

    public Long getAccountId() {
        return accountId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public List<String> getRoleCodes() {
        return roleCodes;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return roleCodes.stream()
                .map(code -> new SimpleGrantedAuthority("ROLE_" + code))
                .toList();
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
