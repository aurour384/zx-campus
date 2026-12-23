package com.zxcampus.insight.port;

import java.time.LocalDateTime;

public record AiSkillVersion(
        Long id,
        Long skillId,
        String version,
        AiSkillStatus status,
        String configText,
        String testOutput,
        String testFailureReason,
        String testedBy,
        LocalDateTime testedAt,
        boolean simulated,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static AiSkillVersion draft(Long skillId, String version, String configText, LocalDateTime now) {
        return new AiSkillVersion(
                null, skillId, version, AiSkillStatus.DRAFT, configText, null, null, null, null, false, now, now);
    }

    public AiSkillVersion withTestResult(
            AiSkillStatus newStatus, String newTestOutput, String newFailureReason,
            String newTestedBy, boolean newSimulated, LocalDateTime now) {
        return new AiSkillVersion(
                id, skillId, version, newStatus, configText, newTestOutput, newFailureReason,
                newTestedBy, now, newSimulated, createdAt, now);
    }

    public AiSkillVersion withStatus(AiSkillStatus newStatus, LocalDateTime now) {
        return new AiSkillVersion(
                id, skillId, version, newStatus, configText, testOutput, testFailureReason,
                testedBy, testedAt, simulated, createdAt, now);
    }
}
