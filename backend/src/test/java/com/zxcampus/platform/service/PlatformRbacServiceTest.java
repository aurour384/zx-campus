package com.zxcampus.platform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.AccountView;
import com.zxcampus.platform.dto.MenuAssignmentRequest;
import com.zxcampus.platform.dto.RoleAssignmentRequest;
import com.zxcampus.platform.dto.RoleView;
import com.zxcampus.platform.entity.PlatformAccount;
import com.zxcampus.platform.entity.PlatformRoleEntity;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import com.zxcampus.platform.mapper.PlatformRbacMapper;
import com.zxcampus.platform.mapper.PlatformRoleMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlatformRbacServiceTest {

    @Mock
    private PlatformAccountMapper accountMapper;

    @Mock
    private PlatformRoleMapper roleMapper;

    @Mock
    private PlatformRbacMapper rbacMapper;

    @Mock
    private PlatformMenuService menuService;

    @Mock
    private PlatformAccessService accessService;

    @InjectMocks
    private PlatformRbacService service;

    @Test
    void replacesAccountRolesAfterValidatingRoleCodes() {
        PlatformUserPrincipal admin = admin();
        when(accountMapper.findById(3001L)).thenReturn(account(3001L, "student"));
        when(accountMapper.findRoleCodes(3001L)).thenReturn(List.of("STUDENT"));
        when(rbacMapper.findRoleIdByCode("STUDENT")).thenReturn(3L);
        when(rbacMapper.findRoleIdByCode("TEACHER")).thenReturn(2L);

        AccountView view = service.assignRoles(
                admin, "3001", new RoleAssignmentRequest(List.of("student", "TEACHER")));

        assertThat(view.accountId()).isEqualTo("3001");
        assertThat(view.roles()).containsExactly("STUDENT", "TEACHER");
        verify(rbacMapper).deleteAccountRoles(3001L);
        verify(accountMapper).insertAccountRole(3001L, "STUDENT");
        verify(accountMapper).insertAccountRole(3001L, "TEACHER");
    }

    @Test
    void cannotRemoveLastActiveAdmin() {
        PlatformUserPrincipal admin = admin();
        when(accountMapper.findById(1L)).thenReturn(account(1L, "admin"));
        when(accountMapper.findRoleCodes(1L)).thenReturn(List.of("ADMIN"));
        when(rbacMapper.findRoleIdByCode("TEACHER")).thenReturn(2L);
        when(rbacMapper.countOtherActiveAdmins(1L)).thenReturn(0);

        assertThatThrownBy(() -> service.assignRoles(
                admin, "1", new RoleAssignmentRequest(List.of("TEACHER"))))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus().value()).isEqualTo(409);
                    assertThat(ex.getCode()).isEqualTo("LAST_ADMIN_REQUIRED");
                });
        verify(rbacMapper, never()).deleteAccountRoles(anyLong());
    }

    @Test
    void replacesRoleMenusAndRejectsUnknownMenu() {
        PlatformUserPrincipal admin = admin();
        PlatformRoleEntity role = role(2L, "TEACHER", "教师");
        when(rbacMapper.findRoleIdByCode("TEACHER")).thenReturn(2L);
        when(rbacMapper.findAllMenuIds()).thenReturn(List.of(1L, 2L, 6L));
        when(roleMapper.selectById(2L)).thenReturn(role);

        RoleView view = service.assignMenus(
                admin, "teacher", new MenuAssignmentRequest(List.of("1", "6")));

        assertThat(view.code()).isEqualTo("TEACHER");
        assertThat(view.menuIds()).containsExactly("1", "6");
        verify(rbacMapper).deleteRoleMenus(2L);
        verify(rbacMapper).insertRoleMenu(2L, 1L);
        verify(rbacMapper).insertRoleMenu(2L, 6L);

        assertThatThrownBy(() -> service.assignMenus(
                admin, "TEACHER", new MenuAssignmentRequest(List.of("999"))))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus().value()).isEqualTo(400));
        verify(rbacMapper, never()).deleteRoleMenus(999L);
    }

    private static PlatformUserPrincipal admin() {
        return new PlatformUserPrincipal(1L, "admin", "hash", "平台管理员", "ACTIVE", List.of("ADMIN"), "ADMIN");
    }

    private static PlatformAccount account(Long id, String username) {
        PlatformAccount account = new PlatformAccount();
        account.setId(id);
        account.setUsername(username);
        account.setDisplayName(username);
        account.setStatus("ACTIVE");
        return account;
    }

    private static PlatformRoleEntity role(Long id, String code, String name) {
        PlatformRoleEntity role = new PlatformRoleEntity();
        role.setId(id);
        role.setCode(code);
        role.setName(name);
        return role;
    }
}
