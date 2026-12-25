package com.zxcampus.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.port.AiTask;
import com.zxcampus.insight.port.AiTaskHandler;
import com.zxcampus.insight.port.AiTaskRepository;
import com.zxcampus.insight.port.AiTaskStatus;
import com.zxcampus.insight.port.AiTaskType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;

class AiTaskServiceTest {

    private final InMemoryAiTaskRepository repository = new InMemoryAiTaskRepository();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-25T02:00:00Z"));
    private final ManualExecutor executor = new ManualExecutor();
    private final AiTaskService service = new AiTaskService(
            repository, executor, null, Duration.ofSeconds(60), clock);

    @Test
    void enqueueReturnsTaskIdBeforeExecutionAndPollRunsQueuedTask() {
        List<AiTask> handled = new ArrayList<>();
        service.register(AiTaskType.AI_INVOCATION, (task, completion) -> {
            handled.add(task);
            completion.complete(AiTaskStatus.SUCCEEDED, null, null);
        });

        AiTask task = service.enqueue(AiTaskType.AI_INVOCATION, "100", null);

        // 先返回任务编号，此时尚未执行
        assertThat(task.id()).isNotNull();
        assertThat(service.task(task.id()).status()).isEqualTo("QUEUED");
        assertThat(handled).isEmpty();
        assertThat(executor.submitted()).hasSize(1);

        executor.runNext();

        assertThat(service.task(task.id()).status()).isEqualTo("SUCCEEDED");
        assertThat(service.task(task.id()).finishedAt()).isNotNull();
        assertThat(handled).hasSize(1);
    }

    @Test
    void duplicateEnqueueForSameBizRefReusesActiveTaskAndRunsOnlyOnce() {
        AtomicBoolean ran = new AtomicBoolean(false);
        service.register(AiTaskType.AI_INVOCATION, (task, completion) -> {
            ran.set(true);
            completion.complete(AiTaskStatus.SUCCEEDED, null, null);
        });

        AiTask first = service.enqueue(AiTaskType.AI_INVOCATION, "200", null);
        AiTask second = service.enqueue(AiTaskType.AI_INVOCATION, "200", null);
        assertThat(second.id()).isEqualTo(first.id());
        assertThat(executor.submitted()).hasSize(1);

        executor.runNext();
        // 终态后释放 active_slot，重试/再次入队生成下一条任务编号
        AiTask third = service.enqueue(AiTaskType.AI_INVOCATION, "200", null);
        assertThat(third.id()).isNotEqualTo(first.id());
        assertThat(third.taskNo()).isEqualTo(2);
        executor.runNext();
        assertThat(ran).isTrue();
        assertThat(repository.claimedOrder()).containsExactly(first.id(), third.id());
    }

    @Test
    void duplicateKeyConflictReusesActiveTaskWhenVisible() {
        // 并发入队撞唯一键后，如果此时能读到在途任务（赢家已提交），直接复用该任务，不再入队/调度第二次
        LocalDateTime now = LocalDateTime.now(clock);
        AiTask active = new AiTask(77L, AiTaskType.AI_INVOCATION, "500", 1, AiTaskStatus.RUNNING,
                null, null, null, now, now, now.plusSeconds(60), null);
        AiTaskRepository repo = mock(AiTaskRepository.class);
        when(repo.findActive(AiTaskType.AI_INVOCATION, "500")).thenReturn(Optional.empty(), Optional.of(active));
        when(repo.nextTaskNo(AiTaskType.AI_INVOCATION, "500")).thenReturn(0);
        when(repo.save(any())).thenThrow(new DuplicateKeyException("uk_ai_task_active"));
        ManualExecutor exec = new ManualExecutor();
        AiTaskService svc = new AiTaskService(repo, exec, null, Duration.ofSeconds(60), clock);

        AiTask task = svc.enqueue(AiTaskType.AI_INVOCATION, "500", null);

        assertThat(task.id()).isEqualTo(77L);
        assertThat(task.taskNo()).isEqualTo(1);
        assertThat(exec.submitted()).isEmpty();
    }

    @Test
    void duplicateKeyConflictWithoutVisibleActiveTaskReturnsConflictInsteadOfServerError() {
        // 并发入队撞唯一键且赢家事务尚未提交（当前事务读不到在途任务）时返回 409 AI_TASK_IN_FLIGHT，而不是 500
        AiTaskRepository repo = mock(AiTaskRepository.class);
        when(repo.findActive(AiTaskType.AI_INVOCATION, "600")).thenReturn(Optional.empty());
        when(repo.nextTaskNo(AiTaskType.AI_INVOCATION, "600")).thenReturn(0);
        when(repo.save(any())).thenThrow(new DuplicateKeyException("uk_ai_task_ref_no"));
        ManualExecutor exec = new ManualExecutor();
        AiTaskService svc = new AiTaskService(repo, exec, null, Duration.ofSeconds(60), clock);

        assertThatThrownBy(() -> svc.enqueue(AiTaskType.AI_INVOCATION, "600", null))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("AI_TASK_IN_FLIGHT");
                });
        assertThat(exec.submitted()).isEmpty();
    }

    @Test
    void rejectedSubmissionStaysQueuedUntilNextPoll() {
        AtomicBoolean rejectFirst = new AtomicBoolean(true);
        Executor flaky = runnable -> {
            if (rejectFirst.getAndSet(false)) {
                throw new RejectedExecutionException("队列已满");
            }
            runnable.run();
        };
        AiTaskService rejectingService = new AiTaskService(
                repository, flaky, null, Duration.ofSeconds(60), clock);
        rejectingService.register(AiTaskType.AI_INVOCATION,
                (task, completion) -> completion.complete(AiTaskStatus.SUCCEEDED, null, null));

        AiTask task = rejectingService.enqueue(AiTaskType.AI_INVOCATION, "300", null);

        assertThat(rejectingService.task(task.id()).status()).isEqualTo("QUEUED");

        rejectingService.poll();

        assertThat(rejectingService.task(task.id()).status()).isEqualTo("SUCCEEDED");
    }

    @Test
    void timedOutRunningTaskIsRecoveredAndLateCompletionCannotWriteResult() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean completionResult = new AtomicBoolean(true);
        List<String> failedEvents = new ArrayList<>();
        Executor async = runnable -> {
            Thread thread = new Thread(runnable, "ai-task-test");
            thread.setDaemon(true);
            thread.start();
        };
        AiTaskService asyncService = new AiTaskService(repository, async, null, Duration.ofSeconds(30), clock);
        asyncService.register(AiTaskType.AI_INVOCATION, new AiTaskHandler() {
            @Override
            public void execute(AiTask task, com.zxcampus.insight.port.AiTaskCompletion completion) {
                started.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                completionResult.set(completion.complete(AiTaskStatus.SUCCEEDED, null, null));
            }

            @Override
            public void onTaskFailed(AiTask task, String errorCode, String errorMessage) {
                failedEvents.add(errorCode + ":" + errorMessage);
            }
        });

        AiTask task = asyncService.enqueue(AiTaskType.AI_INVOCATION, "400", null);
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(asyncService.task(task.id()).status()).isEqualTo("RUNNING");

        // 时间推进到租约过期之后：恢复任务把 RUNNING 置为 FAILED(TASK_TIMEOUT) 并通知业务记录
        clock.advance(Duration.ofSeconds(31));
        asyncService.poll();
        release.countDown();

        long deadline = System.currentTimeMillis() + 5000;
        while (completionResult.get() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertThat(completionResult.get()).isFalse();
        assertThat(asyncService.task(task.id()).status()).isEqualTo("FAILED");
        assertThat(asyncService.task(task.id()).errorCode()).isEqualTo("TASK_TIMEOUT");
        assertThat(failedEvents).containsExactly("TASK_TIMEOUT:任务执行超时，已自动回收");
    }

    @Test
    void handlerExceptionMarksTaskFailedAndNotifiesDomain() {
        List<String> failedEvents = new ArrayList<>();
        service.register(AiTaskType.RECORDING_TRANSCRIBE, new AiTaskHandler() {
            @Override
            public void execute(AiTask task, com.zxcampus.insight.port.AiTaskCompletion completion) {
                throw new IllegalStateException("数据库不可用");
            }

            @Override
            public void onTaskFailed(AiTask task, String errorCode, String errorMessage) {
                failedEvents.add(errorCode + ":" + errorMessage);
            }
        });

        AiTask task = service.enqueue(AiTaskType.RECORDING_TRANSCRIBE, "500", null);
        executor.runNext();

        assertThat(service.task(task.id()).status()).isEqualTo("FAILED");
        assertThat(service.task(task.id()).errorCode()).isEqualTo("TASK_ERROR");
        assertThat(service.task(task.id()).errorMessage()).contains("数据库不可用");
        assertThat(failedEvents).hasSize(1);
        assertThat(failedEvents.get(0)).startsWith("TASK_ERROR:");
    }

    @Test
    void duplicateClaimCannotExecuteSameTaskTwice() {
        AtomicReference<Integer> runs = new AtomicReference<>(0);
        service.register(AiTaskType.AI_INVOCATION, (task, completion) -> {
            runs.set(runs.get() + 1);
            completion.complete(AiTaskStatus.SUCCEEDED, null, null);
        });
        AiTask task = service.enqueue(AiTaskType.AI_INVOCATION, "600", null);

        // 模拟同一任务被重复提交两次（线程池重派/轮询与提交并发）
        executor.runNext();
        executor.submitAgain(task.id());
        executor.runNext();

        assertThat(runs.get()).isEqualTo(1);
        assertThat(repository.claimedOrder()).containsExactly(task.id());
    }

    @Test
    void unknownTaskReturnsNotFound() {
        assertThatThrownBy(() -> service.task(9999L))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("AI_TASK_NOT_FOUND"));
    }

    /** 手动执行器：提交的任务先暂存，由测试显式 runNext() 执行（模拟异步/并发）。 */
    private static final class ManualExecutor implements Executor {

        private final Deque<Runnable> queue = new ArrayDeque<>();
        private final List<Runnable> submitted = new ArrayList<>();
        private Runnable lastRun;

        @Override
        public void execute(Runnable command) {
            queue.add(command);
            submitted.add(command);
        }

        List<Runnable> submitted() {
            return submitted;
        }

        void runNext() {
            Runnable next = queue.poll();
            if (next == null) {
                return;
            }
            lastRun = next;
            next.run();
        }

        void submitAgain(long taskId) {
            // 重新执行同一条 runnable（未执行完时的重复派发）
            if (lastRun != null) {
                queue.add(lastRun);
            }
        }
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
