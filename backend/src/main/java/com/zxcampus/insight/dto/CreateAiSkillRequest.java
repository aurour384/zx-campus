package com.zxcampus.insight.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateAiSkillRequest(
        @NotBlank(message = "不能为空") String agentCode,
        @NotBlank(message = "不能为空") String agentName,
        @NotBlank(message = "不能为空") String skillCode,
        @NotBlank(message = "不能为空") String name,
        @NotBlank(message = "不能为空") String purpose,
        String allowedMaterials,
        String returnTarget) {
}
