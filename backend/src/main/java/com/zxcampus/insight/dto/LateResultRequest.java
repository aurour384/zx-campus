package com.zxcampus.insight.dto;

import jakarta.validation.constraints.NotBlank;

public record LateResultRequest(
        @NotBlank(message = "不能为空") String output,
        Boolean simulated) {
}
