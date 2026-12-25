package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;

public record JobMaterialView(
        String materialId,
        String materialType,
        String refId,
        String label,
        OffsetDateTime createdAt) {
}
