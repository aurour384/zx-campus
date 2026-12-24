package com.zxcampus.insight.port;

import java.time.LocalDateTime;

public record AiSkill(
        Long id,
        String agentCode,
        String agentName,
        String skillCode,
        String name,
        String purpose,
        String allowedMaterials,
        String returnTarget,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
