package com.zxcampus.insight.adapter;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxcampus.insight.entity.AiSkillEntity;
import com.zxcampus.insight.entity.AiSkillVersionEntity;
import com.zxcampus.insight.mapper.AiSkillMapper;
import com.zxcampus.insight.mapper.AiSkillVersionMapper;
import com.zxcampus.insight.port.AiSkill;
import com.zxcampus.insight.port.AiSkillRepository;
import com.zxcampus.insight.port.AiSkillStatus;
import com.zxcampus.insight.port.AiSkillVersion;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class MybatisAiSkillRepository implements AiSkillRepository {

    private final AiSkillMapper skillMapper;
    private final AiSkillVersionMapper versionMapper;

    public MybatisAiSkillRepository(AiSkillMapper skillMapper, AiSkillVersionMapper versionMapper) {
        this.skillMapper = skillMapper;
        this.versionMapper = versionMapper;
    }

    @Override
    public AiSkill saveSkill(AiSkill skill) {
        AiSkillEntity entity = toEntity(skill);
        skillMapper.insert(entity);
        return toRecord(entity);
    }

    @Override
    public Optional<AiSkill> findSkillById(long id) {
        return Optional.ofNullable(skillMapper.selectById(id)).map(this::toRecord);
    }

    @Override
    public Optional<AiSkill> findSkillByCode(String skillCode) {
        AiSkillEntity entity = skillMapper.selectOne(
                new LambdaQueryWrapper<AiSkillEntity>().eq(AiSkillEntity::getSkillCode, skillCode));
        return Optional.ofNullable(entity).map(this::toRecord);
    }

    @Override
    public List<AiSkill> findAllSkills() {
        return skillMapper.selectList(
                new LambdaQueryWrapper<AiSkillEntity>().orderByAsc(AiSkillEntity::getId))
                .stream().map(this::toRecord).toList();
    }

    @Override
    public AiSkillVersion saveVersion(AiSkillVersion version) {
        AiSkillVersionEntity entity = toEntity(version);
        versionMapper.insert(entity);
        return toRecord(entity);
    }

    @Override
    public AiSkillVersion updateVersion(AiSkillVersion version) {
        AiSkillVersionEntity entity = toEntity(version);
        versionMapper.updateById(entity);
        return toRecord(entity);
    }

    @Override
    public Optional<AiSkillVersion> findVersion(long skillId, String version) {
        AiSkillVersionEntity entity = versionMapper.selectOne(new LambdaQueryWrapper<AiSkillVersionEntity>()
                .eq(AiSkillVersionEntity::getSkillId, skillId)
                .eq(AiSkillVersionEntity::getVersion, version));
        return Optional.ofNullable(entity).map(this::toRecord);
    }

    @Override
    public List<AiSkillVersion> findVersions(long skillId) {
        return versionMapper.selectList(new LambdaQueryWrapper<AiSkillVersionEntity>()
                .eq(AiSkillVersionEntity::getSkillId, skillId)
                .orderByAsc(AiSkillVersionEntity::getId))
                .stream().map(this::toRecord).toList();
    }

    private AiSkillEntity toEntity(AiSkill skill) {
        AiSkillEntity entity = new AiSkillEntity();
        entity.setId(skill.id());
        entity.setAgentCode(skill.agentCode());
        entity.setAgentName(skill.agentName());
        entity.setSkillCode(skill.skillCode());
        entity.setName(skill.name());
        entity.setPurpose(skill.purpose());
        entity.setAllowedMaterials(skill.allowedMaterials());
        entity.setReturnTarget(skill.returnTarget());
        entity.setCreatedAt(skill.createdAt());
        entity.setUpdatedAt(skill.updatedAt());
        return entity;
    }

    private AiSkill toRecord(AiSkillEntity entity) {
        return new AiSkill(
                entity.getId(), entity.getAgentCode(), entity.getAgentName(), entity.getSkillCode(),
                entity.getName(), entity.getPurpose(), entity.getAllowedMaterials(), entity.getReturnTarget(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private AiSkillVersionEntity toEntity(AiSkillVersion version) {
        AiSkillVersionEntity entity = new AiSkillVersionEntity();
        entity.setId(version.id());
        entity.setSkillId(version.skillId());
        entity.setVersion(version.version());
        entity.setStatus(version.status().name());
        entity.setConfigText(version.configText());
        entity.setTestOutput(version.testOutput());
        entity.setTestFailureReason(version.testFailureReason());
        entity.setTestedBy(version.testedBy());
        entity.setTestedAt(version.testedAt());
        entity.setSimulated(version.simulated());
        entity.setCreatedAt(version.createdAt());
        entity.setUpdatedAt(version.updatedAt());
        return entity;
    }

    private AiSkillVersion toRecord(AiSkillVersionEntity entity) {
        return new AiSkillVersion(
                entity.getId(), entity.getSkillId(), entity.getVersion(),
                AiSkillStatus.valueOf(entity.getStatus()), entity.getConfigText(),
                entity.getTestOutput(), entity.getTestFailureReason(), entity.getTestedBy(),
                entity.getTestedAt(), Boolean.TRUE.equals(entity.getSimulated()),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }
}
