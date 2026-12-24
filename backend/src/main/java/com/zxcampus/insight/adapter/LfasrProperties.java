package com.zxcampus.insight.adapter;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 讯飞语音转写（LFASR）接入配置。默认 enabled=false：丙06 继续走模拟适配器；
 * app-id / secret-key 只通过环境变量注入，不提交到仓库。
 */
@ConfigurationProperties(prefix = "zx.insight.lfasr")
public record LfasrProperties(
        boolean enabled,
        String appId,
        String secretKey,
        String baseUrl,
        String domain,
        Duration pollInterval,
        int maxPollAttempts) {

    public LfasrProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://raasr.xfyun.cn/api" : baseUrl.trim();
        domain = domain == null || domain.isBlank() ? "edu" : domain.trim();
        pollInterval = pollInterval == null ? Duration.ofSeconds(30) : pollInterval;
        maxPollAttempts = maxPollAttempts <= 0 ? 120 : maxPollAttempts;
    }
}
