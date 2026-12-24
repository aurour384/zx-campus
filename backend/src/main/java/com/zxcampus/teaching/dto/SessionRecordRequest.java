package com.zxcampus.teaching.dto;

import jakarta.validation.constraints.NotBlank;

/** 乙01：保存一次实际授课。计划字段是甲04 场次的快照，允许为空但保存后与实际记录分别保留。 */
public record SessionRecordRequest(
        @NotBlank String classId,
        String courseVersionId,
        String plannedStartAt,
        String plannedEndAt,
        String plannedContent,
        @NotBlank String actualStartAt,
        @NotBlank String actualEndAt,
        @NotBlank String actualContent,
        String progressNote) {
}
