package com.zxcampus.insight.service;

import com.zxcampus.insight.port.AiTask;
import com.zxcampus.insight.port.AiTaskRepository;
import com.zxcampus.insight.port.AiTaskStatus;
import com.zxcampus.insight.port.AiTaskType;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;

/** 测试用内存任务表：模拟 mysql 的唯一键（task_type+biz_ref+task_no、task_type+active_slot）与条件更新。 */
class InMemoryAiTaskRepository implements AiTaskRepository {

    private final Map<Long, AiTask> tasks = new LinkedHashMap<>();
    private final List<Long> claimedOrder = new ArrayList<>();
    private long seq = 0;

    List<Long> claimedOrder() {
        return claimedOrder;
    }

    @Override
    public synchronized AiTask save(AiTask task) {
        String activeSlot = activeSlot(task);
        for (AiTask existing : tasks.values()) {
            if (existing.taskType() == task.taskType() && existing.bizRef().equals(task.bizRef())
                    && existing.taskNo() == task.taskNo()) {
                throw new DuplicateKeyException("uk_ai_task_ref_no");
            }
            if (existing.taskType() == task.taskType() && activeSlot != null
                    && activeSlot.equals(activeSlot(existing))) {
                throw new DuplicateKeyException("uk_ai_task_active");
            }
        }
        AiTask saved = new AiTask(++seq, task.taskType(), task.bizRef(), task.taskNo(), task.status(),
                task.params(), task.errorCode(), task.errorMessage(), task.createdAt(), task.startedAt(),
                task.timeoutAt(), task.finishedAt());
        tasks.put(saved.id(), saved);
        return saved;
    }

    @Override
    public synchronized Optional<AiTask> findById(long id) {
        return Optional.ofNullable(tasks.get(id));
    }

    @Override
    public synchronized Optional<AiTask> findActive(AiTaskType taskType, String bizRef) {
        return tasks.values().stream()
                .filter(task -> task.taskType() == taskType)
                .filter(task -> activeSlot(task) != null && activeSlot(task).equals(bizRef))
                .findFirst();
    }

    @Override
    public synchronized Optional<AiTask> findLatest(AiTaskType taskType, String bizRef) {
        return tasks.values().stream()
                .filter(task -> task.taskType() == taskType && task.bizRef().equals(bizRef))
                .max(Comparator.comparing(AiTask::id));
    }

    @Override
    public synchronized List<AiTask> findQueued(int limit) {
        return tasks.values().stream()
                .filter(task -> task.status() == AiTaskStatus.QUEUED)
                .sorted(Comparator.comparing(AiTask::id))
                .limit(limit)
                .toList();
    }

    @Override
    public synchronized List<AiTask> findTimedOut(LocalDateTime now, int limit) {
        return tasks.values().stream()
                .filter(task -> task.status() == AiTaskStatus.RUNNING)
                .filter(task -> task.timeoutAt() != null && !task.timeoutAt().isAfter(now))
                .sorted(Comparator.comparing(AiTask::id))
                .limit(limit)
                .toList();
    }

    @Override
    public synchronized int nextTaskNo(AiTaskType taskType, String bizRef) {
        return tasks.values().stream()
                .filter(task -> task.taskType() == taskType && task.bizRef().equals(bizRef))
                .mapToInt(AiTask::taskNo)
                .max()
                .orElse(0);
    }

    @Override
    public synchronized boolean claim(long id, LocalDateTime startedAt, LocalDateTime timeoutAt) {
        AiTask task = tasks.get(id);
        if (task == null || task.status() != AiTaskStatus.QUEUED) {
            return false;
        }
        tasks.put(id, new AiTask(task.id(), task.taskType(), task.bizRef(), task.taskNo(),
                AiTaskStatus.RUNNING, task.params(), task.errorCode(), task.errorMessage(), task.createdAt(),
                startedAt, timeoutAt, null));
        claimedOrder.add(id);
        return true;
    }

    @Override
    public synchronized boolean finish(long id, AiTaskStatus status, String errorCode, String errorMessage,
            LocalDateTime finishedAt) {
        AiTask task = tasks.get(id);
        if (task == null || task.status() != AiTaskStatus.RUNNING) {
            return false;
        }
        tasks.put(id, new AiTask(task.id(), task.taskType(), task.bizRef(), task.taskNo(),
                status, task.params(), errorCode, errorMessage, task.createdAt(), task.startedAt(),
                task.timeoutAt(), finishedAt));
        return true;
    }

    @Override
    public synchronized boolean expire(long id, LocalDateTime finishedAt) {
        AiTask task = tasks.get(id);
        if (task == null || task.status() != AiTaskStatus.RUNNING) {
            return false;
        }
        tasks.put(id, new AiTask(task.id(), task.taskType(), task.bizRef(), task.taskNo(),
                AiTaskStatus.FAILED, task.params(), "TASK_TIMEOUT", "任务执行超时，已自动回收",
                task.createdAt(), task.startedAt(), task.timeoutAt(), finishedAt));
        return true;
    }

    private static String activeSlot(AiTask task) {
        return task.status() == AiTaskStatus.QUEUED || task.status() == AiTaskStatus.RUNNING
                ? task.bizRef() : null;
    }
}
