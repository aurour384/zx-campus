package com.zxcampus.platform.dto;

import jakarta.validation.constraints.NotBlank;

public record DictionaryTypeUpdateRequest(
        @NotBlank(message = "类型名称不能为空") String name,
        String status,
        Integer sortOrder) {
}
