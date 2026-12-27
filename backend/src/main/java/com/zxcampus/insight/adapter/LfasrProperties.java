package com.zxcampus.insight.adapter;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 讯飞语音转写（LFASR v2）接入配置。默认 enabled=true：配置了 app-id/secret-key 时走真实服务，未配置时自动回落模拟适配器；
 * app-id / secret-key 只通过环境变量注入，不提交到仓库。
 */
@ConfigurationProperties(prefix = "zx.insight.lfasr")
public record LfasrProperties(
        boolean enabled,
        String appId,
        String secretKey,
        String baseUrl,
        Duration pollInterval,
        int maxPollAttempts) {

    public LfasrProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://raasr.xfyun.cn/v2/api" : baseUrl.trim();
        pollInterval = pollInterval == null ? Duration.ofSeconds(5) : pollInterval;
        maxPollAttempts = maxPollAttempts <= 0 ? 60 : maxPollAttempts;
    }
}
