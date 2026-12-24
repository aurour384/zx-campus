package com.zxcampus.platform.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record FileReferenceRequest(
        @NotBlank(message = "fileId 不能为空") String fileId,
        @NotNull(message = "versionNo 不能为空") @Min(value = 1, message = "versionNo 必须为正整数") Integer versionNo,
        @NotBlank(message = "module 不能为空") String module,
        @NotBlank(message = "businessType 不能为空") String businessType,
        @NotBlank(message = "businessId 不能为空") String businessId) {
}
