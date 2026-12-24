package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TrainingPlanRequest(
        @NotBlank(message = "classId 不能为空") String classId,
        @NotBlank(message = "courseVersionId 不能为空") String courseVersionId,
        @NotBlank(message = "培养计划名称不能为空") @Size(max = 128) String name) {
}
