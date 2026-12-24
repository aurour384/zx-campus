package com.zxcampus.platform.dto;

import jakarta.validation.constraints.NotBlank;

public record DictionaryItemUpdateRequest(
        @NotBlank(message = "选项名称不能为空") String label,
        String status,
        Integer sortOrder) {
}
