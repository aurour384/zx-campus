package com.zxcampus.teaching.dto;

import jakarta.validation.constraints.NotNull;

/** 乙01：负责老师逐人确认课程已学；更正已学结论时 reason 必填。 */
public record ProgressConfirmRequest(
        String classId,
        String courseVersionId,
        String sourceRecordId,
        @NotNull Boolean learned,
        String reason) {
}
