package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 3.16 学习与求职辅助结果（只返回本人）。
 * simulated=true 表示丙07 侧回落到样例/模拟能力，页面必须如实标注。
 */
public record LearningAssistRecordView(
        String id,
        String serviceType,
        String positionRef,
        String positionTitle,
        String positionSource,
        String jobRequirement,
        List<String> selectedMaterials,
        String resultText,
        String evidenceBasis,
        String evidenceGaps,
        boolean simulated,
        OffsetDateTime createdAt) {
}
