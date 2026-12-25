package com.zxcampus.insight.adapter;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.zxcampus.insight.entity.AiTaskEntity;
import com.zxcampus.insight.mapper.AiTaskMapper;
import com.zxcampus.insight.port.AiTask;
import com.zxcampus.insight.port.AiTaskRepository;
import com.zxcampus.insight.port.AiTaskStatus;
import com.zxcampus.insight.port.AiTaskType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class MybatisAiTaskRepository implements AiTaskRepository {

    private final AiTaskMapper taskMapper;

    public MybatisAiTaskRepository(AiTaskMapper taskMapper) {
        this.taskMapper = taskMapper;
    }

    @Override
    public AiTask save(AiTask task) {
        AiTaskEntity entity = toEntity(task);
        taskMapper.insert(entity);
        return toRecord(entity);
    }

    @Override
    public Optional<AiTask> findById(long id) {
        return Optional.ofNullable(taskMapper.selectById(id)).map(this::toRecord);
    }

    @Override
    public Optional<AiTask> findActive(AiTaskType taskType, String bizRef) {
        LambdaQueryWrapper<AiTaskEntity> query = new LambdaQueryWrapper<AiTaskEntity>()
                .eq(AiTaskEntity::getTaskType, taskType.name())
                .eq(AiTaskEntity::getActiveSlot, bizRef)
                .in(AiTaskEntity::getStatus, List.of(AiTaskStatus.QUEUED.name(), AiTaskStatus.RUNNING.name()));
        return taskMapper.selectList(query).stream().findFirst().map(this::toRecord);
    }

    @Override
    public Optional<AiTask> findLatest(AiTaskType taskType, String bizRef) {
        LambdaQueryWrapper<AiTaskEntity> query = new LambdaQueryWrapper<AiTaskEntity>()
                .eq(AiTaskEntity::getTaskType, taskType.name())
                .eq(AiTaskEntity::getBizRef, bizRef)
                .orderByDesc(AiTaskEntity::getId)
                .last("LIMIT 1");
        return taskMapper.selectList(query).stream().findFirst().map(this::toRecord);
    }

    @Override
    public List<AiTask> findQueued(int limit) {
        LambdaQueryWrapper<AiTaskEntity> query = new LambdaQueryWrapper<AiTaskEntity>()
                .eq(AiTaskEntity::getStatus, AiTaskStatus.QUEUED.name())
                .orderByAsc(AiTaskEntity::getId)
                .last("LIMIT " + Math.max(1, limit));
        return taskMapper.selectList(query).stream().map(this::toRecord).toList();
    }

    @Override
    public List<AiTask> findTimedOut(LocalDateTime now, int limit) {
        LambdaQueryWrapper<AiTaskEntity> query = new LambdaQueryWrapper<AiTaskEntity>()
                .eq(AiTaskEntity::getStatus, AiTaskStatus.RUNNING.name())
                .le(AiTaskEntity::getTimeoutAt, now)
                .orderByAsc(AiTaskEntity::getId)
                .last("LIMIT " + Math.max(1, limit));
        return taskMapper.selectList(query).stream().map(this::toRecord).toList();
    }

    @Override
    public int nextTaskNo(AiTaskType taskType, String bizRef) {
        LambdaQueryWrapper<AiTaskEntity> query = new LambdaQueryWrapper<AiTaskEntity>()
                .eq(AiTaskEntity::getTaskType, taskType.name())
                .eq(AiTaskEntity::getBizRef, bizRef)
                .orderByDesc(AiTaskEntity::getTaskNo)
                .last("LIMIT 1");
        return taskMapper.selectList(query).stream()
                .findFirst()
                .map(entity -> entity.getTaskNo() == null ? 0 : entity.getTaskNo())
                .orElse(0);
    }

    @Override
    public boolean claim(long id, LocalDateTime startedAt, LocalDateTime timeoutAt) {
        LambdaUpdateWrapper<AiTaskEntity> update = new LambdaUpdateWrapper<AiTaskEntity>()
                .eq(AiTaskEntity::getId, id)
                .eq(AiTaskEntity::getStatus, AiTaskStatus.QUEUED.name())
                .set(AiTaskEntity::getStatus, AiTaskStatus.RUNNING.name())
                .set(AiTaskEntity::getStartedAt, startedAt)
                .set(AiTaskEntity::getTimeoutAt, timeoutAt);
        return taskMapper.update(null, update) == 1;
    }

    @Override
    public boolean finish(long id, AiTaskStatus status, String errorCode, String errorMessage, LocalDateTime finishedAt) {
        LambdaUpdateWrapper<AiTaskEntity> update = new LambdaUpdateWrapper<AiTaskEntity>()
                .eq(AiTaskEntity::getId, id)
                .eq(AiTaskEntity::getStatus, AiTaskStatus.RUNNING.name())
                .set(AiTaskEntity::getStatus, status.name())
                .set(AiTaskEntity::getErrorCode, errorCode)
                .set(AiTaskEntity::getErrorMessage, errorMessage)
                .set(AiTaskEntity::getActiveSlot, null)
                .set(AiTaskEntity::getFinishedAt, finishedAt);
        return taskMapper.update(null, update) == 1;
    }

    @Override
    public boolean expire(long id, LocalDateTime finishedAt) {
        LambdaUpdateWrapper<AiTaskEntity> update = new LambdaUpdateWrapper<AiTaskEntity>()
                .eq(AiTaskEntity::getId, id)
                .eq(AiTaskEntity::getStatus, AiTaskStatus.RUNNING.name())
                .set(AiTaskEntity::getStatus, AiTaskStatus.FAILED.name())
                .set(AiTaskEntity::getErrorCode, "TASK_TIMEOUT")
                .set(AiTaskEntity::getErrorMessage, "任务执行超时，已自动回收")
                .set(AiTaskEntity::getActiveSlot, null)
                .set(AiTaskEntity::getFinishedAt, finishedAt);
        return taskMapper.update(null, update) == 1;
    }

    private AiTaskEntity toEntity(AiTask task) {
        AiTaskEntity entity = new AiTaskEntity();
        entity.setId(task.id());
        entity.setTaskType(task.taskType().name());
        entity.setBizRef(task.bizRef());
        entity.setTaskNo(task.taskNo());
        entity.setStatus(task.status().name());
        entity.setParams(task.params());
        entity.setErrorCode(task.errorCode());
        entity.setErrorMessage(task.errorMessage());
        entity.setActiveSlot(task.status() == AiTaskStatus.QUEUED ? task.bizRef() : null);
        entity.setCreatedAt(task.createdAt());
        entity.setStartedAt(task.startedAt());
        entity.setTimeoutAt(task.timeoutAt());
        entity.setFinishedAt(task.finishedAt());
        return entity;
    }

    private AiTask toRecord(AiTaskEntity entity) {
        return new AiTask(
                entity.getId(), AiTaskType.valueOf(entity.getTaskType()), entity.getBizRef(),
                entity.getTaskNo() == null ? 0 : entity.getTaskNo(), AiTaskStatus.valueOf(entity.getStatus()),
                entity.getParams(), entity.getErrorCode(), entity.getErrorMessage(),
                entity.getCreatedAt(), entity.getStartedAt(), entity.getTimeoutAt(), entity.getFinishedAt());
    }
}
