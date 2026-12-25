package com.zxcampus.teaching.dto;

import java.time.LocalDateTime;
import java.util.List;

/** 乙07 结果页：只返回本人，展示匹配依据与欠缺证据，并标明是否调用真实服务。 */
public record JobMatchView(
        Long id,
        String positionId,
        String positionTitle,
        String positionSource,
        String jobRequirement,
        List<String> materials,
        String resultText,
        String evidenceBasis,
        String evidenceGaps,
        boolean simulated,
        LocalDateTime createdAt) {
}
