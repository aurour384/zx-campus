package com.zxcampus.platform.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.dto.AccountView;
import com.zxcampus.platform.dto.ClassScopeView;
import com.zxcampus.platform.dto.MenuAssignmentRequest;
import com.zxcampus.platform.dto.MenuItemView;
import com.zxcampus.platform.dto.RoleAssignmentRequest;
import com.zxcampus.platform.dto.RoleView;
import com.zxcampus.platform.entity.PlatformAccount;
import com.zxcampus.platform.entity.PlatformRoleEntity;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import com.zxcampus.platform.mapper.PlatformRbacMapper;
import com.zxcampus.platform.mapper.PlatformRoleMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.support.PlatformIds;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 丁02：账号角色分配、角色菜单分配与班级范围查询；操作结果均按当前活动角色校验。 */
@Service
public class PlatformRbacService {

    private final PlatformAccountMapper accountMapper;
    private final PlatformRoleMapper roleMapper;
    private final PlatformRbacMapper rbacMapper;
    private final PlatformMenuService menuService;
    private final PlatformAccessService accessService;

    public PlatformRbacService(
            PlatformAccountMapper accountMapper,
            PlatformRoleMapper roleMapper,
            PlatformRbacMapper rbacMapper,
            PlatformMenuService menuService,
            PlatformAccessService accessService) {
        this.accountMapper = accountMapper;
        this.roleMapper = roleMapper;
        this.rbacMapper = rbacMapper;
        this.menuService = menuService;
        this.accessService = accessService;
    }

    public List<AccountView> listAccounts(PlatformUserPrincipal principal) {
        accessService.requireAdmin(principal);
        return accountMapper.findAllAccounts().stream()
                .map(account -> toView(account, accountMapper.findRoleCodes(account.getId())))
                .toList();
    }

    public List<RoleView> listRoles(PlatformUserPrincipal principal) {
        accessService.requireAdmin(principal);
        return roleMapper.selectList(Wrappers.lambdaQuery(PlatformRoleEntity.class)
                        .orderByAsc(PlatformRoleEntity::getId)).stream()
                .map(role -> new RoleView(
                        String.valueOf(role.getId()),
                        role.getCode(),
                        role.getName(),
                        role.getDescription(),
                        rbacMapper.findMenuIdsByRoleId(role.getId()).stream().map(String::valueOf).toList()))
                .toList();
    }

    public List<MenuItemView> listMenus(PlatformUserPrincipal principal) {
        accessService.requireAdmin(principal);
        return menuService.listAllMenus();
    }

    @Transactional
    public AccountView assignRoles(
            PlatformUserPrincipal principal, String accountIdText, RoleAssignmentRequest request) {
        accessService.requireAdmin(principal);
        Long accountId = PlatformIds.parse(accountIdText, "accountId");
        PlatformAccount account = accountMapper.findById(accountId);
        if (account == null) {
            throw ApiException.notFound("ACCOUNT_NOT_FOUND", "未找到该账号");
        }
        Set<String> roleCodes = new LinkedHashSet<>();
        for (String raw : request.roleCodes()) {
            String code = raw.trim().toUpperCase(Locale.ROOT);
            if (rbacMapper.findRoleIdByCode(code) == null) {
                throw ApiException.badRequest("ROLE_NOT_FOUND", "未找到角色：" + code);
            }
            roleCodes.add(code);
        }
        if (roleCodes.isEmpty()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "至少选择一个角色");
        }
        List<String> existing = accountMapper.findRoleCodes(accountId);
        if (existing.contains("ADMIN")
                && !roleCodes.contains("ADMIN")
                && rbacMapper.countOtherActiveAdmins(accountId) == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "LAST_ADMIN_REQUIRED", "不能移除最后一个有效管理员的管理员角色");
        }
        rbacMapper.deleteAccountRoles(accountId);
        for (String code : roleCodes) {
            accountMapper.insertAccountRole(accountId, code);
        }
        return toView(account, List.copyOf(roleCodes));
    }

    @Transactional
    public RoleView assignMenus(
            PlatformUserPrincipal principal, String roleCodeText, MenuAssignmentRequest request) {
        accessService.requireAdmin(principal);
        String roleCode = roleCodeText.trim().toUpperCase(Locale.ROOT);
        Long roleId = rbacMapper.findRoleIdByCode(roleCode);
        if (roleId == null) {
            throw ApiException.notFound("ROLE_NOT_FOUND", "未找到该角色");
        }
        Set<Long> allowedMenuIds = new HashSet<>(rbacMapper.findAllMenuIds());
        Set<Long> menuIds = new LinkedHashSet<>();
        for (String raw : request.menuIds()) {
            Long menuId = PlatformIds.parse(raw, "menuId");
            if (!allowedMenuIds.contains(menuId)) {
                throw ApiException.badRequest("MENU_NOT_FOUND", "未找到菜单：" + raw);
            }
            menuIds.add(menuId);
        }
        rbacMapper.deleteRoleMenus(roleId);
        for (Long menuId : menuIds) {
            rbacMapper.insertRoleMenu(roleId, menuId);
        }
        PlatformRoleEntity role = roleMapper.selectById(roleId);
        if (role == null) {
            throw ApiException.notFound("ROLE_NOT_FOUND", "未找到该角色");
        }
        return new RoleView(
                String.valueOf(role.getId()),
                role.getCode(),
                role.getName(),
                role.getDescription(),
                menuIds.stream().map(String::valueOf).toList());
    }

    public ClassScopeView classScope(PlatformUserPrincipal principal) {
        PlatformClassScope scope = accessService.classScope(principal);
        return new ClassScopeView(scope.allClasses(), scope.classIdStrings());
    }

    private static AccountView toView(PlatformAccount account, List<String> roles) {
        return new AccountView(
                String.valueOf(account.getId()),
                account.getUsername(),
                account.getDisplayName(),
                account.getStatus(),
                roles);
    }
}
