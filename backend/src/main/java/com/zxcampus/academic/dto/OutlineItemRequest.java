package com.zxcampus.academic.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record OutlineItemRequest(
        @NotBlank(message = "courseVersionId 不能为空") String courseVersionId,
        String parentId,
        @NotBlank(message = "level 不能为空") String level,
        @NotBlank(message = "目录名称不能为空") @Size(max = 128) String name,
        @Size(max = 255) String coreTechnology,
        @NotNull(message = "标准课时不能为空") @Min(value = 1, message = "标准课时必须为正整数") Integer standardHours,
        Integer sortOrder,
        Boolean aiReviewed) {
}
