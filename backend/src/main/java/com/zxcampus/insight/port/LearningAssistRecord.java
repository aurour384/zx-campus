package com.zxcampus.insight.port;

import java.time.LocalDateTime;

public record LearningAssistRecord(
        Long id,
        String studentId,
        String viewerId,
        String serviceType,
        String positionRef,
        String jobRequirement,
        String selectedMaterials,
        String inputText,
        String resultText,
        String evidenceBasis,
        String evidenceGaps,
        boolean simulated,
        LocalDateTime createdAt) {
}
