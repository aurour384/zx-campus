package com.zxcampus.insight.dto;

import jakarta.validation.constraints.NotBlank;

public record InvokeAiWorkflowRequest(
        @NotBlank(message = "不能为空") String bizId,
        String inputPayload) {
}
