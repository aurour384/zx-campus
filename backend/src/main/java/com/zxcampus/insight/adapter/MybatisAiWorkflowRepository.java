package com.zxcampus.insight.adapter;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxcampus.insight.entity.AiWorkflowEntity;
import com.zxcampus.insight.entity.AiWorkflowStepEntity;
import com.zxcampus.insight.mapper.AiWorkflowMapper;
import com.zxcampus.insight.mapper.AiWorkflowStepMapper;
import com.zxcampus.insight.port.AiWorkflow;
import com.zxcampus.insight.port.AiWorkflowRepository;
import com.zxcampus.insight.port.AiWorkflowStatus;
import com.zxcampus.insight.port.AiWorkflowStep;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class MybatisAiWorkflowRepository implements AiWorkflowRepository {

    private final AiWorkflowMapper workflowMapper;
    private final AiWorkflowStepMapper stepMapper;

    public MybatisAiWorkflowRepository(AiWorkflowMapper workflowMapper, AiWorkflowStepMapper stepMapper) {
        this.workflowMapper = workflowMapper;
        this.stepMapper = stepMapper;
    }

    @Override
    public AiWorkflow saveWorkflow(AiWorkflow workflow) {
        AiWorkflowEntity entity = toEntity(workflow);
        workflowMapper.insert(entity);
        return toRecord(entity);
    }

    @Override
    public AiWorkflow updateWorkflow(AiWorkflow workflow) {
        AiWorkflowEntity entity = toEntity(workflow);
        workflowMapper.updateById(entity);
        return toRecord(entity);
    }

    @Override
    public Optional<AiWorkflow> findWorkflowById(long id) {
        return Optional.ofNullable(workflowMapper.selectById(id)).map(this::toRecord);
    }

    @Override
    public Optional<AiWorkflow> findWorkflowByCode(String workflowCode) {
        AiWorkflowEntity entity = workflowMapper.selectOne(
                new LambdaQueryWrapper<AiWorkflowEntity>().eq(AiWorkflowEntity::getWorkflowCode, workflowCode));
        return Optional.ofNullable(entity).map(this::toRecord);
    }

    @Override
    public List<AiWorkflow> findAllWorkflows() {
        return workflowMapper.selectList(
                new LambdaQueryWrapper<AiWorkflowEntity>().orderByAsc(AiWorkflowEntity::getId))
                .stream().map(this::toRecord).toList();
    }

    @Override
    public AiWorkflowStep saveStep(AiWorkflowStep step) {
        AiWorkflowStepEntity entity = toEntity(step);
        stepMapper.insert(entity);
        return toRecord(entity);
    }

    @Override
    public void deleteSteps(long workflowId) {
        stepMapper.delete(new LambdaQueryWrapper<AiWorkflowStepEntity>()
                .eq(AiWorkflowStepEntity::getWorkflowId, workflowId));
    }

    @Override
    public List<AiWorkflowStep> findSteps(long workflowId) {
        return stepMapper.selectList(new LambdaQueryWrapper<AiWorkflowStepEntity>()
                .eq(AiWorkflowStepEntity::getWorkflowId, workflowId)
                .orderByAsc(AiWorkflowStepEntity::getStepOrder))
                .stream().map(this::toRecord).toList();
    }

    private AiWorkflowEntity toEntity(AiWorkflow workflow) {
        AiWorkflowEntity entity = new AiWorkflowEntity();
        entity.setId(workflow.id());
        entity.setWorkflowCode(workflow.workflowCode());
        entity.setName(workflow.name());
        entity.setPurpose(workflow.purpose());
        entity.setScene(workflow.scene());
        entity.setStatus(workflow.status().name());
        entity.setVerifiedBy(workflow.verifiedBy());
        entity.setVerifiedAt(workflow.verifiedAt());
        entity.setVerifyMessage(workflow.verifyMessage());
        entity.setPublishedBy(workflow.publishedBy());
        entity.setPublishedAt(workflow.publishedAt());
        entity.setDisabledBy(workflow.disabledBy());
        entity.setDisabledAt(workflow.disabledAt());
        entity.setCreatedAt(workflow.createdAt());
        entity.setUpdatedAt(workflow.updatedAt());
        return entity;
    }

    private AiWorkflow toRecord(AiWorkflowEntity entity) {
        return new AiWorkflow(
                entity.getId(), entity.getWorkflowCode(), entity.getName(), entity.getPurpose(), entity.getScene(),
                AiWorkflowStatus.valueOf(entity.getStatus()), entity.getVerifiedBy(), entity.getVerifiedAt(),
                entity.getVerifyMessage(), entity.getPublishedBy(), entity.getPublishedAt(),
                entity.getDisabledBy(), entity.getDisabledAt(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private AiWorkflowStepEntity toEntity(AiWorkflowStep step) {
        AiWorkflowStepEntity entity = new AiWorkflowStepEntity();
        entity.setId(step.id());
        entity.setWorkflowId(step.workflowId());
        entity.setStepOrder(step.stepOrder());
        entity.setSkillCode(step.skillCode());
        entity.setSkillVersion(step.skillVersion());
        entity.setInputSource(step.inputSource());
        entity.setOutputTarget(step.outputTarget());
        entity.setCreatedAt(step.createdAt());
        return entity;
    }

    private AiWorkflowStep toRecord(AiWorkflowStepEntity entity) {
        return new AiWorkflowStep(
                entity.getId(), entity.getWorkflowId(), entity.getStepOrder(), entity.getSkillCode(),
                entity.getSkillVersion(), entity.getInputSource(), entity.getOutputTarget(), entity.getCreatedAt());
    }
}
