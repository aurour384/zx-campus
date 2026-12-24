package com.zxcampus.insight.port;

import java.util.List;
import java.util.Optional;

public interface AiSkillRepository {

    AiSkill saveSkill(AiSkill skill);

    Optional<AiSkill> findSkillById(long id);

    Optional<AiSkill> findSkillByCode(String skillCode);

    List<AiSkill> findAllSkills();

    AiSkillVersion saveVersion(AiSkillVersion version);

    AiSkillVersion updateVersion(AiSkillVersion version);

    Optional<AiSkillVersion> findVersion(long skillId, String version);

    List<AiSkillVersion> findVersions(long skillId);
}
