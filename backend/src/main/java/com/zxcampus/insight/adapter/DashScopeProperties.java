package com.zxcampus.insight.adapter;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 通义千问（DashScope OpenAI 兼容接口）接入配置。默认 enabled=true：配置了 api-key 时走真实服务，未配置时自动回落模拟适配器；
 * api-key 只通过环境变量注入，不提交到仓库。
 */
@ConfigurationProperties(prefix = "zx.insight.dashscope")
public record DashScopeProperties(
        boolean enabled,
        String apiKey,
        String baseUrl,
        String model,
        Duration timeout,
        boolean enableThinking) {

    public DashScopeProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank()
                ? "https://dashscope.aliyuncs.com/compatible-mode/v1"
                : stripTrailingSlash(baseUrl.trim());
        model = model == null || model.isBlank() ? "qwen3.8-flash" : model.trim();
        timeout = timeout == null ? Duration.ofSeconds(60) : timeout;
    }

    private static String stripTrailingSlash(String value) {
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
