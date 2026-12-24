package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.LearningAssistRecord;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

public record LearningAssistResultView(
        Long id,
        String serviceType,
        String positionRef,
        String jobRequirement,
        List<String> selectedMaterials,
        String resultText,
        String evidenceBasis,
        String evidenceGaps,
        boolean simulated,
        LocalDateTime createdAt) {

    public static LearningAssistResultView from(LearningAssistRecord record) {
        List<String> materials = record.selectedMaterials() == null || record.selectedMaterials().isBlank()
                ? List.of()
                : Arrays.stream(record.selectedMaterials().split(",")).map(String::trim).filter(item -> !item.isEmpty()).toList();
        return new LearningAssistResultView(
                record.id(), record.serviceType(), record.positionRef(), record.jobRequirement(),
                materials, record.resultText(), record.evidenceBasis(), record.evidenceGaps(),
                record.simulated(), record.createdAt());
    }
}
