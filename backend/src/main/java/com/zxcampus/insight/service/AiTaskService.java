package com.zxcampus.insight.service;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.AiTaskView;
import com.zxcampus.insight.port.AiTask;
import com.zxcampus.insight.port.AiTaskCompletion;
import com.zxcampus.insight.port.AiTaskHandler;
import com.zxcampus.insight.port.AiTaskRepository;
import com.zxcampus.insight.port.AiTaskStatus;
import com.zxcampus.insight.port.AiTaskType;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * AI 异步任务调度：MySQL 任务表（insight_ai_task）+ 有界线程池。
 * <ul>
 *   <li>入队后立即返回任务编号（{@link AiTask#id()}），由有界线程池异步执行；队列满时任务留在 QUEUED，由轮询兜底派发。</li>
 *   <li>原子领取（QUEUED→RUNNING）与唯一键 active_slot 保证同一业务记录不重复执行；
 *       处理器写入业务结果前先条件完成（RUNNING→终态），已被超时回收的任务丢弃迟到结果，不重复写结果。</li>
 *   <li>定时回收超时的 RUNNING 任务（TASK_TIMEOUT）并把对应业务记录标记失败。</li>
 * </ul>
 */
@Service
public class AiTaskService {

    private static final ZoneId CST = ZoneId.of("Asia/Shanghai");
    private static final int POLL_BATCH = 16;
    private static final int RECOVER_BATCH = 20;

    private final AiTaskRepository repository;
    private final Executor executor;
    private final TransactionTemplate transactionTemplate;
    private final Duration timeout;
    private final Clock clock;
    private final Map<AiTaskType, AiTaskHandler> handlers = new EnumMap<>(AiTaskType.class);

    @Autowired
    public AiTaskService(
            AiTaskRepository repository,
            @Qualifier("insightAiTaskExecutor") Executor executor,
            PlatformTransactionManager transactionManager,
            @Value("${zx.insight.async.timeout-seconds:120}") long timeoutSeconds) {
        this(repository, executor, new TransactionTemplate(transactionManager),
                Duration.ofSeconds(timeoutSeconds), Clock.system(CST));
    }

    AiTaskService(
            AiTaskRepository repository,
            Executor executor,
            TransactionTemplate transactionTemplate,
            Duration timeout,
            Clock clock) {
        this.repository = repository;
        this.executor = executor;
        this.transactionTemplate = transactionTemplate;
        this.timeout = timeout;
        this.clock = clock;
    }

    /** 业务服务注册处理器（按任务类型路由）。 */
    public synchronized void register(AiTaskType taskType, AiTaskHandler handler) {
        handlers.put(taskType, handler);
    }

    /**
     * 入队任务并返回任务编号。同一业务记录已有排队/执行中的任务时直接返回该任务（幂等，不重复执行）。
     * 若当前处于事务中，任务在当前事务提交后才提交给线程池。
     */
    public AiTask enqueue(AiTaskType taskType, String bizRef, String params) {
        Optional<AiTask> active = repository.findActive(taskType, bizRef);
        if (active.isPresent()) {
            return active.get();
        }
        int taskNo = repository.nextTaskNo(taskType, bizRef) + 1;
        AiTask saved;
        try {
            saved = repository.save(AiTask.queued(taskType, bizRef, taskNo, params, LocalDateTime.now(clock)));
        } catch (DuplicateKeyException ex) {
            // 并发重复入队（如两个并发 retry）同时通过上面的 findActive 后，后者会撞 uk_ai_task_active /
            // uk_ai_task_ref_no。此时赢家的事务可能尚未提交，当前事务读不到在途任务；不能把原始
            // DuplicateKeyException 抛成 500：能读到在途任务就复用（幂等，不重复执行），读不到则按
            // 「已有在途任务」返回 409，由调用方稍后刷新任务状态或重试。
            return repository.findActive(taskType, bizRef)
                    .orElseThrow(() -> ApiException.conflict("AI_TASK_IN_FLIGHT",
                            "该业务记录已有在途任务，请稍后刷新查看任务状态"));
        }
        schedule(saved.id());
        return saved;
    }

    public Optional<AiTaskView> latestTask(AiTaskType taskType, String bizRef) {
        return repository.findLatest(taskType, bizRef).map(AiTaskView::from);
    }

    public Optional<AiTaskView> latestTask(AiTaskType first, AiTaskType second, String bizRef) {
        AiTaskView a = latestTask(first, bizRef).orElse(null);
        AiTaskView b = latestTask(second, bizRef).orElse(null);
        if (a == null) {
            return Optional.ofNullable(b);
        }
        if (b == null) {
            return Optional.of(a);
        }
        return Long.parseLong(a.id()) >= Long.parseLong(b.id()) ? Optional.of(a) : Optional.of(b);
    }

    public AiTaskView task(long id) {
        return repository.findById(id).map(AiTaskView::from)
                .orElseThrow(() -> ApiException.notFound("AI_TASK_NOT_FOUND", "AI 任务不存在"));
    }

    /** 调度器：先回收超时任务，再把排队任务派发到有界线程池（队列满则留待下次轮询）。 */
    @Scheduled(fixedDelayString = "${zx.insight.async.poll-interval-ms:1000}")
    public void poll() {
        recoverTimedOut();
        for (AiTask task : repository.findQueued(POLL_BATCH)) {
            if (!submit(task.id())) {
                break;
            }
        }
    }

    private void schedule(long taskId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submit(taskId);
                }
            });
        } else {
            submit(taskId);
        }
    }

    private boolean submit(long taskId) {
        try {
            executor.execute(() -> runTask(taskId));
            return true;
        } catch (RejectedExecutionException ex) {
            // 有界队列已满：任务保持 QUEUED，由 poll() 兜底
            return false;
        }
    }

    void runTask(long taskId) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (!repository.claim(taskId, now, now.plus(timeout))) {
            return;
        }
        AiTask task = repository.findById(taskId).orElse(null);
        if (task == null) {
            return;
        }
        AiTaskHandler handler = handlers.get(task.taskType());
        if (handler == null) {
            repository.finish(taskId, AiTaskStatus.FAILED, "NO_HANDLER", "未找到任务处理器", LocalDateTime.now(clock));
            return;
        }
        AiTaskCompletion completion = (status, errorCode, errorMessage) ->
                repository.finish(taskId, status, errorCode, errorMessage, LocalDateTime.now(clock));
        try {
            inTransaction(() -> handler.execute(task, completion));
        } catch (RuntimeException ex) {
            String detail = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            String message = "任务执行异常：" + detail;
            if (message.length() > 480) {
                message = message.substring(0, 480);
            }
            failTask(task, handler, "TASK_ERROR", message);
        }
    }

    private void recoverTimedOut() {
        LocalDateTime now = LocalDateTime.now(clock);
        for (AiTask task : repository.findTimedOut(now, RECOVER_BATCH)) {
            AiTaskHandler handler = handlers.get(task.taskType());
            try {
                inTransaction(() -> {
                    if (repository.expire(task.id(), LocalDateTime.now(clock)) && handler != null) {
                        handler.onTaskFailed(task, "TASK_TIMEOUT", "任务执行超时，已自动回收");
                    }
                });
            } catch (RuntimeException ignored) {
                // 回收失败留待下次轮询
            }
        }
    }

    private void failTask(AiTask task, AiTaskHandler handler, String errorCode, String errorMessage) {
        try {
            inTransaction(() -> {
                if (repository.finish(task.id(), AiTaskStatus.FAILED, errorCode, errorMessage,
                        LocalDateTime.now(clock))) {
                    handler.onTaskFailed(task, errorCode, errorMessage);
                }
            });
        } catch (RuntimeException ignored) {
            // 任务保持 RUNNING 时会由超时回收兜底
        }
    }

    private void inTransaction(Runnable body) {
        if (transactionTemplate == null) {
            body.run();
        } else {
            transactionTemplate.executeWithoutResult(status -> body.run());
        }
    }
}
