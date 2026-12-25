package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;

public record QuestionFollowupView(
        String followupId,
        String teacherId,
        String teacherName,
        String content,
        OffsetDateTime createdAt) {
}
