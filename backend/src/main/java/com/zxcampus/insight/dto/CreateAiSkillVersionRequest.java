package com.zxcampus.insight.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateAiSkillVersionRequest(
        @NotBlank(message = "不能为空") String version,
        String configText) {
}
