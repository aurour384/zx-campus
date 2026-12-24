package com.zxcampus.platform.controller;

import com.zxcampus.platform.dto.AccountView;
import com.zxcampus.platform.dto.ClassScopeView;
import com.zxcampus.platform.dto.MenuAssignmentRequest;
import com.zxcampus.platform.dto.MenuItemView;
import com.zxcampus.platform.dto.RoleAssignmentRequest;
import com.zxcampus.platform.dto.RoleView;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformRbacService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "platform-账号角色", description = "丁02 · G01/G02/SYS01–SYS03 角色与班级权限")
public class PlatformRbacController {

    private final PlatformRbacService service;

    public PlatformRbacController(PlatformRbacService service) {
        this.service = service;
    }

    @GetMapping("/accounts")
    @Operation(summary = "账号及角色列表，仅当前活动角色为系统管理员时可用")
    public List<AccountView> listAccounts(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.listAccounts(principal);
    }

    @PutMapping("/accounts/{accountId}/roles")
    @Operation(summary = "替换账号角色；不能移除最后一个有效管理员")
    public AccountView assignRoles(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String accountId,
            @Valid @RequestBody RoleAssignmentRequest request) {
        return service.assignRoles(principal, accountId, request);
    }

    @GetMapping("/roles")
    @Operation(summary = "角色及菜单分配列表")
    public List<RoleView> listRoles(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.listRoles(principal);
    }

    @GetMapping("/menus")
    @Operation(summary = "全部菜单选项")
    public List<MenuItemView> listMenus(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.listMenus(principal);
    }

    @PutMapping("/roles/{roleCode}/menus")
    @Operation(summary = "替换角色菜单")
    public RoleView assignMenus(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String roleCode,
            @Valid @RequestBody MenuAssignmentRequest request) {
        return service.assignMenus(principal, roleCode, request);
    }

    @GetMapping("/scope/classes")
    @Operation(summary = "当前活动角色可访问的班级范围")
    public ClassScopeView classScope(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.classScope(principal);
    }
}
