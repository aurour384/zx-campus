package com.zxcampus.teaching.dto;

import jakarta.validation.constraints.NotBlank;

/** 乙01：授课记录更正，必须写明原因；每个被改字段各记一条更正日志。 */
public record SessionRecordCorrectionRequest(
        String actualStartAt,
        String actualEndAt,
        String actualContent,
        String progressNote,
        @NotBlank String reason) {
}
