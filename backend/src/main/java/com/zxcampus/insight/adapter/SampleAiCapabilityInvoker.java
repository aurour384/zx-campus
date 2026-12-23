package com.zxcampus.insight.adapter;

import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 样例能力适配器（模拟，不是真实模型或转写服务）。
 * 结果统一标注 simulated=true，输出文本带「模拟」字样；真实服务接入后替换本适配器。
 * 能力版本号包含 "fail" 时：同一业务对象的首次调用返回失败，重试返回成功，用于演示失败原因留存与重试。
 */
@Component
public class SampleAiCapabilityInvoker implements AiCapabilityPort {

    private final Map<String, AtomicInteger> attemptsByTarget = new ConcurrentHashMap<>();

    @Override
    public boolean simulated() {
        return true;
    }

    @Override
    public AiCapabilityResult invoke(AiCapabilityRequest request) {
        String targetKey = request.bizType() + "|" + request.bizId() + "|" + request.capabilityCode();
        if (failsOnFirstAttempt(request.capabilityVersion())
                && attemptsByTarget.computeIfAbsent(targetKey, key -> new AtomicInteger()).incrementAndGet() == 1) {
            return AiCapabilityResult.failed(true, "SAMPLE_CAPABILITY_FAILURE",
                    "模拟：能力服务暂时不可用，请稍后重试");
        }
        StringBuilder output = new StringBuilder("模拟结果：能力 ")
                .append(request.capabilityCode()).append("@").append(request.capabilityVersion())
                .append(" 已处理 ").append(request.bizType()).append("/").append(request.bizId());
        if (StringUtils.hasText(request.inputVersion())) {
            output.append("（资料版本 ").append(request.inputVersion()).append("）");
        }
        output.append("。未接入真实服务，结果仅供演示。");
        return AiCapabilityResult.succeeded(true, output.toString());
    }

    private static boolean failsOnFirstAttempt(String capabilityVersion) {
        return capabilityVersion != null && capabilityVersion.toLowerCase(Locale.ROOT).contains("fail");
    }
}
