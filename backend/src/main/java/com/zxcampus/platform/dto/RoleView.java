package com.zxcampus.platform.dto;

import java.util.List;

public record RoleView(
        String roleId,
        String code,
        String name,
        String description,
        List<String> menuIds) {
}
