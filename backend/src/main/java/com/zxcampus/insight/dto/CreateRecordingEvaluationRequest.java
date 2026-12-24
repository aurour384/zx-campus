package com.zxcampus.insight.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateRecordingEvaluationRequest(
        @NotBlank(message = "不能为空") String recordingId,
        String sessionRef,
        String teachingRequirement,
        String transcriptVersion,
        String evaluateVersion,
        @NotBlank(message = "不能为空") String operator) {
}
