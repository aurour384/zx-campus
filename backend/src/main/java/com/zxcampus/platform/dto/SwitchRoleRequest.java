package com.zxcampus.platform.dto;

import jakarta.validation.constraints.NotBlank;

public record SwitchRoleRequest(@NotBlank(message = "请选择角色") String roleCode) {
}
