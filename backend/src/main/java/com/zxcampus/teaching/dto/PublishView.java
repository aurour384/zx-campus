package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;

public record PublishView(
        String batchId,
        String batchNo,
        String status,
        int receiverCount,
        OffsetDateTime publishedAt) {
}
