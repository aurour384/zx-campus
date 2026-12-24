package com.zxcampus.platform.service;

import com.zxcampus.platform.dto.MenuItemView;
import com.zxcampus.platform.entity.PlatformMenu;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import com.zxcampus.platform.mapper.PlatformRbacMapper;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class PlatformMenuService {

    private final PlatformAccountMapper accountMapper;
    private final PlatformRbacMapper rbacMapper;

    public PlatformMenuService(PlatformAccountMapper accountMapper, PlatformRbacMapper rbacMapper) {
        this.accountMapper = accountMapper;
        this.rbacMapper = rbacMapper;
    }

    public List<MenuItemView> listEnabledMenus(Long accountId, String roleCode) {
        return accountMapper.findEnabledMenusByAccountAndRole(accountId, roleCode).stream()
                .map(PlatformMenuService::toView)
                .toList();
    }

    public List<MenuItemView> listAllMenus() {
        return rbacMapper.findAllMenus().stream()
                .map(PlatformMenuService::toView)
                .toList();
    }

    private static MenuItemView toView(PlatformMenu menu) {
        return new MenuItemView(
                String.valueOf(menu.getId()),
                menu.getParentId() == null ? null : String.valueOf(menu.getParentId()),
                menu.getCode(),
                menu.getName(),
                menu.getPath(),
                menu.getIcon(),
                menu.getSortOrder() == null ? 0 : menu.getSortOrder());
    }
}
