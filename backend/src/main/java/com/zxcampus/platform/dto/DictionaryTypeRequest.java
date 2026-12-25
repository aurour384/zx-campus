package com.zxcampus.platform.dto;

import jakarta.validation.constraints.NotBlank;

public record DictionaryTypeRequest(
        @NotBlank(message = "类型编码不能为空") String code,
        @NotBlank(message = "类型名称不能为空") String name,
        String status,
        Integer sortOrder) {
}
