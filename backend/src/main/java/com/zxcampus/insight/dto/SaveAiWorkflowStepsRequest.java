package com.zxcampus.insight.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record SaveAiWorkflowStepsRequest(
        @NotEmpty(message = "至少需要一个编排步骤") @Valid List<Step> steps) {

    public record Step(
            @NotNull(message = "不能为空") @Min(value = 1, message = "从 1 开始") Integer stepOrder,
            @NotBlank(message = "不能为空") String skillCode,
            @NotBlank(message = "不能为空") String skillVersion,
            @NotBlank(message = "不能为空") String inputSource,
            @NotBlank(message = "不能为空") String outputTarget) {
    }
}
