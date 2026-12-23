package com.zxcampus.insight.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateAiWorkflowRequest(
        @NotBlank(message = "不能为空") String workflowCode,
        @NotBlank(message = "不能为空") String name,
        @NotBlank(message = "不能为空") String purpose,
        String scene) {
}
