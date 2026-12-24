package com.zxcampus.insight.adapter;

import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * 组装通义千问客户端：仅当 zx.insight.dashscope.enabled=true 时创建，默认不装配、不发起真实调用。
 */
@Configuration
@EnableConfigurationProperties(DashScopeProperties.class)
public class DashScopeClientConfig {

    @Bean
    @ConditionalOnProperty(prefix = "zx.insight.dashscope", name = "enabled", havingValue = "true")
    public DashScopeClient dashScopeClient(DashScopeProperties properties) {
        if (!StringUtils.hasText(properties.apiKey())) {
            throw new IllegalStateException(
                    "已启用通义千问，但未配置 zx.insight.dashscope.api-key（环境变量 DASHSCOPE_API_KEY）");
        }
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        Duration timeout = properties.timeout();
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        RestClient restClient = RestClient.builder().requestFactory(requestFactory).build();
        return new DashScopeClient(restClient, properties.baseUrl(), properties.apiKey(),
                properties.model(), properties.enableThinking());
    }
}
