package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;

public record StudentProgressView(
        String studentId,
        String classId,
        String courseVersionId,
        boolean learned,
        OffsetDateTime learnedAt,
        String confirmedBy) {
}
