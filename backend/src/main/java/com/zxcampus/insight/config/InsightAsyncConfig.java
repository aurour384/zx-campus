package com.zxcampus.insight.config;

import java.util.concurrent.ThreadPoolExecutor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * AI 异步任务的有界线程池与调度开关（PRD 非功能「异步」）：
 * 有界队列满时拒绝提交，任务保留在 MySQL 任务表中由轮询兜底，不丢任务也不无限堆积线程。
 */
@Configuration
@EnableScheduling
public class InsightAsyncConfig {

    @Bean("insightAiTaskExecutor")
    public ThreadPoolTaskExecutor insightAiTaskExecutor(
            @Value("${zx.insight.async.core-size:2}") int coreSize,
            @Value("${zx.insight.async.max-size:4}") int maxSize,
            @Value("${zx.insight.async.queue-capacity:64}") int queueCapacity) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(Math.max(1, coreSize));
        executor.setMaxPoolSize(Math.max(Math.max(1, coreSize), maxSize));
        executor.setQueueCapacity(Math.max(0, queueCapacity));
        executor.setThreadNamePrefix("insight-ai-task-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.initialize();
        return executor;
    }
}
