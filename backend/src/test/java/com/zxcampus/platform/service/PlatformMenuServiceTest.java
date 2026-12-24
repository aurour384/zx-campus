package com.zxcampus.platform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.zxcampus.platform.dto.MenuItemView;
import com.zxcampus.platform.entity.PlatformMenu;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import com.zxcampus.platform.mapper.PlatformRbacMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlatformMenuServiceTest {

    @Mock
    private PlatformAccountMapper accountMapper;

    @Mock
    private PlatformRbacMapper rbacMapper;

    @InjectMocks
    private PlatformMenuService menuService;

    @Test
    void listsEnabledMenusForActiveRoleInRepositoryOrder() {
        when(accountMapper.findEnabledMenusByAccountAndRole(2L, "TEACHER"))
                .thenReturn(List.of(menu(1L, null, "insight.batch-stats", "作业批次统计", "/insight/batch-stats", 10),
                        menu(2L, 1L, "platform.accounts", "账号管理", "/platform/accounts", 20)));

        List<MenuItemView> menus = menuService.listEnabledMenus(2L, "TEACHER");

        assertThat(menus).containsExactly(
                new MenuItemView("1", null, "insight.batch-stats", "作业批次统计", "/insight/batch-stats", null, 10),
                new MenuItemView("2", "1", "platform.accounts", "账号管理", "/platform/accounts", null, 20));
    }

    @Test
    void returnsEmptyWhenRoleHasNoMenu() {
        when(accountMapper.findEnabledMenusByAccountAndRole(3L, "STUDENT")).thenReturn(List.of());

        assertThat(menuService.listEnabledMenus(3L, "STUDENT")).isEmpty();
    }

    private static PlatformMenu menu(Long id, Long parentId, String code, String name, String path, int sortOrder) {
        PlatformMenu menu = new PlatformMenu();
        menu.setId(id);
        menu.setParentId(parentId);
        menu.setCode(code);
        menu.setName(name);
        menu.setPath(path);
        menu.setSortOrder(sortOrder);
        menu.setStatus("ENABLED");
        return menu;
    }
}
