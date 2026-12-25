package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;

public record JobPositionView(
        String positionId,
        String title,
        String source,
        String duties,
        String skillRequirements,
        String status,
        OffsetDateTime updatedAt) {
}
