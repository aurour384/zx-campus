package com.zxcampus.platform.service;

import com.zxcampus.platform.dto.CurrentUserView;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import org.springframework.stereotype.Service;

@Service
public class PlatformAuthService {

    private final PlatformMenuService menuService;

    public PlatformAuthService(PlatformMenuService menuService) {
        this.menuService = menuService;
    }

    public CurrentUserView toCurrentUserView(PlatformUserPrincipal principal) {
        return new CurrentUserView(
                String.valueOf(principal.getAccountId()),
                principal.getUsername(),
                principal.getDisplayName(),
                principal.getAllRoleCodes(),
                principal.getActiveRoleCode(),
                menuService.listEnabledMenus(principal.getAccountId(), principal.getActiveRoleCode()));
    }
}
