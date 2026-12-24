package com.zxcampus.platform.dto;

import java.time.OffsetDateTime;

public record VideoView(
        String videoId,
        String fileId,
        String sessionId,
        String classId,
        String status,
        String transcriptStatus,
        String evaluationStatus,
        String uploadedBy,
        OffsetDateTime createdAt) {
}
