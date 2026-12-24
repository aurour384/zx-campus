package com.zxcampus.platform.dto;

import java.util.List;

/**
 * 登录用户视图。accountId 以字符串传输，避免 JavaScript 安全整数范围问题。
 */
public record CurrentUserView(
        String accountId,
        String username,
        String displayName,
        List<String> roles,
        String activeRole,
        List<MenuItemView> menus) {
}
