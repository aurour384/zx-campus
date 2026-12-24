package com.zxcampus.platform.dto;

import jakarta.validation.constraints.NotBlank;

public record DictionaryItemRequest(
        @NotBlank(message = "选项编码不能为空") String code,
        @NotBlank(message = "选项名称不能为空") String label,
        @NotBlank(message = "存储值不能为空") String storageValue,
        Integer sortOrder) {
}
