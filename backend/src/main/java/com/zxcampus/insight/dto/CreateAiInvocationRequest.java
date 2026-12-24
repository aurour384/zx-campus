package com.zxcampus.insight.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateAiInvocationRequest(
        @NotBlank(message = "不能为空") String bizType,
        @NotBlank(message = "不能为空") String bizId,
        @NotBlank(message = "不能为空") String capabilityCode,
        @NotBlank(message = "不能为空") String capabilityVersion,
        String inputVersion,
        @NotBlank(message = "不能为空") String initiatorId,
        String resultTarget,
        String inputPayload) {
}
