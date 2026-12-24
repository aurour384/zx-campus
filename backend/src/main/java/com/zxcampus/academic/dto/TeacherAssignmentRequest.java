package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotBlank;

public record TeacherAssignmentRequest(
        @NotBlank(message = "trainingPlanId 不能为空") String trainingPlanId,
        @NotBlank(message = "outlineItemId 不能为空") String outlineItemId,
        @NotBlank(message = "teacherId 不能为空") String teacherId) {
}
