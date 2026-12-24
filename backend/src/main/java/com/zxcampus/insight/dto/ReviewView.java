package com.zxcampus.insight.dto;

import java.time.OffsetDateTime;

public record ReviewView(
        String result,
        OffsetDateTime decidedAt,
        String comment
) {
}
