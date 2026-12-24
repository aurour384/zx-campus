package com.zxcampus.academic.dto;

import java.time.LocalDateTime;

public record CoursePublicationView(
        String courseVersionId,
        String versionCode,
        String name,
        int stageCount,
        int topicCount,
        int chapterCount,
        int lessonCount,
        int totalHours,
        LocalDateTime publishedAt) {
}
