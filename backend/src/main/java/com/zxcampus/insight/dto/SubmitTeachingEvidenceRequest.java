package com.zxcampus.insight.dto;

import jakarta.validation.constraints.NotBlank;

public record SubmitTeachingEvidenceRequest(
        @NotBlank(message = "不能为空") String evidenceType,
        @NotBlank(message = "不能为空") String evidenceRef,
        String description,
        @NotBlank(message = "不能为空") String operator) {
}
