package com.zxcampus.platform.service;

import com.zxcampus.platform.dto.MenuItemView;
import com.zxcampus.platform.entity.PlatformMenu;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class PlatformMenuService {

    private final PlatformAccountMapper accountMapper;

    public PlatformMenuService(PlatformAccountMapper accountMapper) {
        this.accountMapper = accountMapper;
    }

    public List<MenuItemView> listEnabledMenus(Long accountId) {
        return accountMapper.findEnabledMenusByAccountId(accountId).stream()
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
