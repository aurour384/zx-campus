package com.zxcampus.insight.dto;

import jakarta.validation.constraints.NotBlank;

public record TestAiSkillVersionRequest(
        @NotBlank(message = "不能为空") String operator) {
}
