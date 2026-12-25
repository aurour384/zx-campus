package com.zxcampus.platform.dto;

import java.time.OffsetDateTime;

public record MessageView(
        String messageId,
        String recipientAccountId,
        String eventKey,
        String title,
        String content,
        String sourceType,
        String sourceId,
        String actionPath,
        OffsetDateTime readAt,
        OffsetDateTime completedAt,
        OffsetDateTime createdAt) {
}
