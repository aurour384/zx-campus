package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;

public record SessionStudentView(
        String studentId,
        String studentName,
        boolean completed,
        OffsetDateTime completedAt) {
}
