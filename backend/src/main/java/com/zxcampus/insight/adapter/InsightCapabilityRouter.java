package com.zxcampus.insight.adapter;

import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 外部能力调用路由：真实适配器（讯飞转写、通义千问等）按 supports 接管对应能力编号，
 * 其余能力由样例适配器兜底。真实适配器均未启用时全部走模拟结果。
 */
@Component
@Primary
public class InsightCapabilityRouter implements AiCapabilityPort {

    private final SampleAiCapabilityInvoker sampleInvoker;
    private final ObjectProvider<AiCapabilityPort> adapters;

    public InsightCapabilityRouter(
            SampleAiCapabilityInvoker sampleInvoker, ObjectProvider<AiCapabilityPort> adapters) {
        this.sampleInvoker = sampleInvoker;
        this.adapters = adapters;
    }

    @Override
    public boolean simulated() {
        return realAdapters().stream().allMatch(AiCapabilityPort::simulated);
    }

    @Override
    public AiCapabilityResult invoke(AiCapabilityRequest request) {
        for (AiCapabilityPort adapter : realAdapters()) {
            if (adapter.supports(request.capabilityCode())) {
                return adapter.invoke(request);
            }
        }
        return sampleInvoker.invoke(request);
    }

    private List<AiCapabilityPort> realAdapters() {
        return adapters.orderedStream()
                .filter(adapter -> adapter != this && adapter != sampleInvoker)
                .toList();
    }
}
