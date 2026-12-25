package com.zxcampus.insight.port;

/** 任务完成回调：仅在任务仍为 RUNNING 时写入终态。 */
@FunctionalInterface
public interface AiTaskCompletion {

    boolean complete(AiTaskStatus status, String errorCode, String errorMessage);
}
