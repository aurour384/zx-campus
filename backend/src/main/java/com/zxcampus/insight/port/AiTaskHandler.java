package com.zxcampus.insight.port;

/** AI 异步任务处理器：由丙03/丙06 业务服务注册，按任务类型执行。 */
public interface AiTaskHandler {

    /**
     * 执行任务。须在写入业务结果前调用 {@link AiTaskCompletion#complete}；
     * 返回 false 表示任务已被超时回收，本次执行不得再写业务结果（丢弃迟到结果）。
     */
    void execute(AiTask task, AiTaskCompletion completion);

    /** 任务因超时或执行异常失败时，把对应业务记录标记为失败并保留原因。 */
    default void onTaskFailed(AiTask task, String errorCode, String errorMessage) {
    }
}
