package com.zxcampus.insight.port;

public record JobPosition(
        String positionId,
        String title,
        String source,
        String duties,
        String skillRequirements,
        boolean simulated) {
}
