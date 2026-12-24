package com.zxcampus.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record MenuAssignmentRequest(
        @NotNull(message = "菜单列表不能为空") List<@NotBlank(message = "菜单编号不能为空") String> menuIds) {
}
