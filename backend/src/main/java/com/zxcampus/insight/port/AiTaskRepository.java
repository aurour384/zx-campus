package com.zxcampus.insight.port;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** AI 异步任务表（insight 自有表）的读写端口。 */
public interface AiTaskRepository {

    AiTask save(AiTask task);

    Optional<AiTask> findById(long id);

    /** 同一业务记录在途（QUEUED/RUNNING）的任务；受唯一键约束最多一条。 */
    Optional<AiTask> findActive(AiTaskType taskType, String bizRef);

    Optional<AiTask> findLatest(AiTaskType taskType, String bizRef);

    List<AiTask> findQueued(int limit);

    List<AiTask> findTimedOut(LocalDateTime now, int limit);

    int nextTaskNo(AiTaskType taskType, String bizRef);

    /** 领取任务：仅 QUEUED → RUNNING 成功（原子更新），返回是否领取到。 */
    boolean claim(long id, LocalDateTime startedAt, LocalDateTime timeoutAt);

    /** 完成任务：仅 RUNNING → 终态成功（原子更新）；返回 false 表示已被超时回收，调用方不得再写业务结果。 */
    boolean finish(long id, AiTaskStatus status, String errorCode, String errorMessage, LocalDateTime finishedAt);

    /** 超时回收：仅 RUNNING → FAILED(TASK_TIMEOUT)。 */
    boolean expire(long id, LocalDateTime finishedAt);
}
