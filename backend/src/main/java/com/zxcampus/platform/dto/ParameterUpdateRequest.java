package com.zxcampus.platform.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;

public record ParameterUpdateRequest(
        @NotBlank(message = "参数值不能为空") String value,
        @NotNull(message = "expectedVersion 不能为空") Integer expectedVersion,
        String note) {
}
