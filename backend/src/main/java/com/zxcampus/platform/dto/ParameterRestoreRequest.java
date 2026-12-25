package com.zxcampus.platform.dto;

import jakarta.validation.constraints.NotNull;

public record ParameterRestoreRequest(
        @NotNull(message = "historyVersion 不能为空") Integer historyVersion,
        @NotNull(message = "expectedVersion 不能为空") Integer expectedVersion,
        String note) {
}
