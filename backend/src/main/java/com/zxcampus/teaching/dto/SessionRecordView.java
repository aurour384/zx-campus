package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;

public record SessionRecordView(
        String recordId,
        String sessionId,
        String classId,
        String courseVersionId,
        String teacherId,
        OffsetDateTime plannedStartAt,
        OffsetDateTime plannedEndAt,
        String plannedContent,
        OffsetDateTime actualStartAt,
        OffsetDateTime actualEndAt,
        String actualContent,
        String progressNote,
        String status,
        OffsetDateTime createdAt) {
}
