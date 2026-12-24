package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.AiSkill;
import java.util.List;

public record AiSkillView(
        Long id,
        String agentCode,
        String agentName,
        String skillCode,
        String name,
        String purpose,
        String allowedMaterials,
        String returnTarget,
        String publishedVersion,
        String latestVersion,
        String latestStatus,
        List<AiSkillVersionView> versions) {

    public static AiSkillView summary(AiSkill skill, String publishedVersion, String latestVersion, String latestStatus) {
        return new AiSkillView(
                skill.id(), skill.agentCode(), skill.agentName(), skill.skillCode(), skill.name(),
                skill.purpose(), skill.allowedMaterials(), skill.returnTarget(),
                publishedVersion, latestVersion, latestStatus, List.of());
    }

    public static AiSkillView detail(AiSkill skill, List<AiSkillVersionView> versions) {
        String published = versions.stream()
                .filter(item -> "PUBLISHED".equals(item.status()))
                .map(AiSkillVersionView::version)
                .findFirst().orElse(null);
        AiSkillVersionView latest = versions.isEmpty() ? null : versions.get(versions.size() - 1);
        return new AiSkillView(
                skill.id(), skill.agentCode(), skill.agentName(), skill.skillCode(), skill.name(),
                skill.purpose(), skill.allowedMaterials(), skill.returnTarget(),
                published, latest == null ? null : latest.version(), latest == null ? null : latest.status(),
                versions);
    }
}
