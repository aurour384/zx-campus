package com.zxcampus.insight.port;

/**
 * 模型 / 转写等外部能力的统一调用端口。业务层只依赖本接口，
 * 由适配器决定调用真实服务还是样例模拟，并通过 simulated 标明结果来源。
 */
public interface AiCapabilityPort {

    AiCapabilityResult invoke(AiCapabilityRequest request);

    /** 当前实现的调用结果是否来自模拟样本；用于调用异常时的结果来源标注。 */
    default boolean simulated() {
        return false;
    }
}
