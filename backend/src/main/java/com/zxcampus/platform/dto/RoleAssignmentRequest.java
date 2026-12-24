package com.zxcampus.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record RoleAssignmentRequest(
        @NotEmpty(message = "至少选择一个角色") List<@NotBlank(message = "角色编码不能为空") String> roleCodes) {
}
