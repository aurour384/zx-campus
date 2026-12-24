package com.zxcampus.academic.dto;

import java.time.LocalDateTime;

public record CourseVersionView(
        String courseVersionId,
        String versionCode,
        String name,
        String status,
        LocalDateTime publishedAt) {
}
