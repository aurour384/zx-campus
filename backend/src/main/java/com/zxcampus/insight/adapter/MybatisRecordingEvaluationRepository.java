package com.zxcampus.insight.adapter;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxcampus.insight.entity.RecordingEvaluationAttemptEntity;
import com.zxcampus.insight.entity.RecordingEvaluationEntity;
import com.zxcampus.insight.mapper.RecordingEvaluationAttemptMapper;
import com.zxcampus.insight.mapper.RecordingEvaluationMapper;
import com.zxcampus.insight.port.AiAttemptStatus;
import com.zxcampus.insight.port.RecordingEvaluation;
import com.zxcampus.insight.port.RecordingEvaluationAttempt;
import com.zxcampus.insight.port.RecordingEvaluationRepository;
import com.zxcampus.insight.port.RecordingEvaluationStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class MybatisRecordingEvaluationRepository implements RecordingEvaluationRepository {

    private final RecordingEvaluationMapper evaluationMapper;
    private final RecordingEvaluationAttemptMapper attemptMapper;

    public MybatisRecordingEvaluationRepository(RecordingEvaluationMapper evaluationMapper,
                                                RecordingEvaluationAttemptMapper attemptMapper) {
        this.evaluationMapper = evaluationMapper;
        this.attemptMapper = attemptMapper;
    }

    @Override
    public RecordingEvaluation save(RecordingEvaluation evaluation) {
        RecordingEvaluationEntity entity = toEntity(evaluation);
        evaluationMapper.insert(entity);
        return toRecord(entity);
    }

    @Override
    public RecordingEvaluation update(RecordingEvaluation evaluation) {
        RecordingEvaluationEntity entity = toEntity(evaluation);
        evaluationMapper.updateById(entity);
        return toRecord(entity);
    }

    @Override
    public Optional<RecordingEvaluation> findById(long id) {
        return Optional.ofNullable(evaluationMapper.selectById(id)).map(this::toRecord);
    }

    @Override
    public List<RecordingEvaluation> findAll(String recordingId) {
        LambdaQueryWrapper<RecordingEvaluationEntity> query = new LambdaQueryWrapper<RecordingEvaluationEntity>()
                .eq(StringUtils.hasText(recordingId), RecordingEvaluationEntity::getRecordingId, recordingId)
                .orderByDesc(RecordingEvaluationEntity::getId);
        return evaluationMapper.selectList(query).stream().map(this::toRecord).toList();
    }

    @Override
    public RecordingEvaluationAttempt saveAttempt(RecordingEvaluationAttempt attempt) {
        RecordingEvaluationAttemptEntity entity = toEntity(attempt);
        attemptMapper.insert(entity);
        return toRecord(entity);
    }

    @Override
    public List<RecordingEvaluationAttempt> findAttempts(long evaluationId) {
        return attemptMapper.selectList(new LambdaQueryWrapper<RecordingEvaluationAttemptEntity>()
                .eq(RecordingEvaluationAttemptEntity::getEvaluationId, evaluationId)
                .orderByAsc(RecordingEvaluationAttemptEntity::getAttemptNo))
                .stream().map(this::toRecord).toList();
    }

    private RecordingEvaluationEntity toEntity(RecordingEvaluation evaluation) {
        RecordingEvaluationEntity entity = new RecordingEvaluationEntity();
        entity.setId(evaluation.id());
        entity.setRecordingId(evaluation.recordingId());
        entity.setSessionRef(evaluation.sessionRef());
        entity.setTeachingRequirement(evaluation.teachingRequirement());
        entity.setStatus(evaluation.status().name());
        entity.setTranscriptText(evaluation.transcriptText());
        entity.setTranscriptVersion(evaluation.transcriptVersion());
        entity.setTranscriptError(evaluation.transcriptError());
        entity.setTranscriptSimulated(evaluation.transcriptSimulated());
        entity.setEvaluationOutput(evaluation.evaluationOutput());
        entity.setEvaluationVersion(evaluation.evaluationVersion());
        entity.setEvaluationError(evaluation.evaluationError());
        entity.setSimulated(evaluation.simulated());
        entity.setCreatedBy(evaluation.createdBy());
        entity.setCreatedAt(evaluation.createdAt());
        entity.setUpdatedAt(evaluation.updatedAt());
        return entity;
    }

    private RecordingEvaluation toRecord(RecordingEvaluationEntity entity) {
        return new RecordingEvaluation(
                entity.getId(), entity.getRecordingId(), entity.getSessionRef(), entity.getTeachingRequirement(),
                RecordingEvaluationStatus.valueOf(entity.getStatus()), entity.getTranscriptText(),
                entity.getTranscriptVersion(), entity.getTranscriptError(), entity.getTranscriptSimulated(),
                entity.getEvaluationOutput(), entity.getEvaluationVersion(), entity.getEvaluationError(),
                Boolean.TRUE.equals(entity.getSimulated()),
                entity.getCreatedBy(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private RecordingEvaluationAttemptEntity toEntity(RecordingEvaluationAttempt attempt) {
        RecordingEvaluationAttemptEntity entity = new RecordingEvaluationAttemptEntity();
        entity.setId(attempt.id());
        entity.setEvaluationId(attempt.evaluationId());
        entity.setAttemptNo(attempt.attemptNo());
        entity.setStatus(attempt.status().name());
        entity.setSimulated(attempt.simulated());
        entity.setOutputText(attempt.output());
        entity.setErrorMessage(attempt.errorMessage());
        entity.setCreatedAt(attempt.createdAt());
        return entity;
    }

    private RecordingEvaluationAttempt toRecord(RecordingEvaluationAttemptEntity entity) {
        return new RecordingEvaluationAttempt(
                entity.getId(), entity.getEvaluationId(), entity.getAttemptNo(),
                AiAttemptStatus.valueOf(entity.getStatus()), Boolean.TRUE.equals(entity.getSimulated()),
                entity.getOutputText(), entity.getErrorMessage(), entity.getCreatedAt());
    }
}
