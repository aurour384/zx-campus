package com.zxcampus.insight.port;

/** AI 异步任务状态：QUEUED 排队、RUNNING 执行中、SUCCEEDED/FAILED 终态。 */
public enum AiTaskStatus {
    QUEUED,
    RUNNING,
    SUCCEEDED,
    FAILED
}
