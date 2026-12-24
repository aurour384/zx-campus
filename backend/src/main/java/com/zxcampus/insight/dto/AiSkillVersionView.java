package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.AiSkillVersion;
import java.time.LocalDateTime;

public record AiSkillVersionView(
        Long id,
        String version,
        String status,
        String configText,
        String testOutput,
        String testFailureReason,
        String testedBy,
        LocalDateTime testedAt,
        boolean simulated,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static AiSkillVersionView from(AiSkillVersion version) {
        return new AiSkillVersionView(
                version.id(), version.version(), version.status().name(), version.configText(),
                version.testOutput(), version.testFailureReason(), version.testedBy(), version.testedAt(),
                version.simulated(), version.createdAt(), version.updatedAt());
    }
}
