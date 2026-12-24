package com.zxcampus.insight.port;

import java.time.LocalDateTime;

public record AiWorkflowStep(
        Long id,
        Long workflowId,
        int stepOrder,
        String skillCode,
        String skillVersion,
        String inputSource,
        String outputTarget,
        LocalDateTime createdAt) {
}
