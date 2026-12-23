package com.zxcampus.insight.adapter;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxcampus.insight.entity.AiInvocationAttemptEntity;
import com.zxcampus.insight.entity.AiInvocationEntity;
import com.zxcampus.insight.mapper.AiInvocationAttemptMapper;
import com.zxcampus.insight.mapper.AiInvocationMapper;
import com.zxcampus.insight.port.AiAttemptStatus;
import com.zxcampus.insight.port.AiInvocation;
import com.zxcampus.insight.port.AiInvocationAttempt;
import com.zxcampus.insight.port.AiInvocationRepository;
import com.zxcampus.insight.port.AiInvocationStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class MybatisAiInvocationRepository implements AiInvocationRepository {

    private final AiInvocationMapper invocationMapper;
    private final AiInvocationAttemptMapper attemptMapper;

    public MybatisAiInvocationRepository(AiInvocationMapper invocationMapper,
                                         AiInvocationAttemptMapper attemptMapper) {
        this.invocationMapper = invocationMapper;
        this.attemptMapper = attemptMapper;
    }

    @Override
    public AiInvocation save(AiInvocation invocation) {
        AiInvocationEntity entity = toEntity(invocation);
        invocationMapper.insert(entity);
        return toRecord(entity);
    }

    @Override
    public AiInvocation update(AiInvocation invocation) {
        AiInvocationEntity entity = toEntity(invocation);
        invocationMapper.updateById(entity);
        return toRecord(entity);
    }

    @Override
    public Optional<AiInvocation> findById(long id) {
        AiInvocationEntity entity = invocationMapper.selectById(id);
        return Optional.ofNullable(entity).map(this::toRecord);
    }

    @Override
    public List<AiInvocation> findAll(String bizType, String bizId, AiInvocationStatus status) {
        LambdaQueryWrapper<AiInvocationEntity> query = new LambdaQueryWrapper<AiInvocationEntity>()
                .eq(StringUtils.hasText(bizType), AiInvocationEntity::getBizType, bizType)
                .eq(StringUtils.hasText(bizId), AiInvocationEntity::getBizId, bizId)
                .eq(status != null, AiInvocationEntity::getStatus, status == null ? null : status.name())
                .orderByDesc(AiInvocationEntity::getId);
        return invocationMapper.selectList(query).stream().map(this::toRecord).toList();
    }

    @Override
    public AiInvocationAttempt saveAttempt(AiInvocationAttempt attempt) {
        AiInvocationAttemptEntity entity = toEntity(attempt);
        attemptMapper.insert(entity);
        return toRecord(entity);
    }

    @Override
    public List<AiInvocationAttempt> findAttempts(long invocationId) {
        LambdaQueryWrapper<AiInvocationAttemptEntity> query = new LambdaQueryWrapper<AiInvocationAttemptEntity>()
                .eq(AiInvocationAttemptEntity::getInvocationId, invocationId)
                .orderByAsc(AiInvocationAttemptEntity::getAttemptNo);
        return attemptMapper.selectList(query).stream().map(this::toRecord).toList();
    }

    private AiInvocationEntity toEntity(AiInvocation invocation) {
        AiInvocationEntity entity = new AiInvocationEntity();
        entity.setId(invocation.id());
        entity.setBizType(invocation.bizType());
        entity.setBizId(invocation.bizId());
        entity.setCapabilityCode(invocation.capabilityCode());
        entity.setCapabilityVersion(invocation.capabilityVersion());
        entity.setInputVersion(invocation.inputVersion());
        entity.setInitiatorId(invocation.initiatorId());
        entity.setStatus(invocation.status().name());
        entity.setResultTarget(invocation.resultTarget());
        entity.setInputPayload(invocation.inputPayload());
        entity.setErrorCode(invocation.errorCode());
        entity.setErrorMessage(invocation.errorMessage());
        entity.setSimulated(invocation.simulated());
        entity.setAdoptedAttemptId(invocation.adoptedAttemptId());
        entity.setAdoptedOutput(invocation.adoptedOutput());
        entity.setConfirmedBy(invocation.confirmedBy());
        entity.setConfirmedAt(invocation.confirmedAt());
        entity.setCreatedAt(invocation.createdAt());
        entity.setUpdatedAt(invocation.updatedAt());
        return entity;
    }

    private AiInvocation toRecord(AiInvocationEntity entity) {
        return new AiInvocation(
                entity.getId(),
                entity.getBizType(),
                entity.getBizId(),
                entity.getCapabilityCode(),
                entity.getCapabilityVersion(),
                entity.getInputVersion(),
                entity.getInitiatorId(),
                AiInvocationStatus.valueOf(entity.getStatus()),
                entity.getResultTarget(),
                entity.getInputPayload(),
                entity.getErrorCode(),
                entity.getErrorMessage(),
                Boolean.TRUE.equals(entity.getSimulated()),
                entity.getAdoptedAttemptId(),
                entity.getAdoptedOutput(),
                entity.getConfirmedBy(),
                entity.getConfirmedAt(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    private AiInvocationAttemptEntity toEntity(AiInvocationAttempt attempt) {
        AiInvocationAttemptEntity entity = new AiInvocationAttemptEntity();
        entity.setId(attempt.id());
        entity.setInvocationId(attempt.invocationId());
        entity.setAttemptNo(attempt.attemptNo());
        entity.setStatus(attempt.status().name());
        entity.setSimulated(attempt.simulated());
        entity.setOutputText(attempt.output());
        entity.setErrorCode(attempt.errorCode());
        entity.setErrorMessage(attempt.errorMessage());
        entity.setLateResult(attempt.lateResult());
        entity.setStartedAt(attempt.startedAt());
        entity.setFinishedAt(attempt.finishedAt());
        entity.setCreatedAt(attempt.createdAt());
        return entity;
    }

    private AiInvocationAttempt toRecord(AiInvocationAttemptEntity entity) {
        return new AiInvocationAttempt(
                entity.getId(),
                entity.getInvocationId(),
                entity.getAttemptNo(),
                AiAttemptStatus.valueOf(entity.getStatus()),
                Boolean.TRUE.equals(entity.getSimulated()),
                entity.getOutputText(),
                entity.getErrorCode(),
                entity.getErrorMessage(),
                Boolean.TRUE.equals(entity.getLateResult()),
                entity.getStartedAt(),
                entity.getFinishedAt(),
                entity.getCreatedAt());
    }
}
