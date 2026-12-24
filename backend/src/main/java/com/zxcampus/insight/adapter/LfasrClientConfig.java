package com.zxcampus.insight.adapter;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * 组装讯飞语音转写客户端：仅当 zx.insight.lfasr.enabled=true 时创建，默认不装配、不发起真实调用。
 */
@Configuration
@EnableConfigurationProperties(LfasrProperties.class)
public class LfasrClientConfig {

    @Bean
    @ConditionalOnProperty(prefix = "zx.insight.lfasr", name = "enabled", havingValue = "true")
    public LfasrClient lfasrClient(LfasrProperties properties) {
        if (!StringUtils.hasText(properties.appId()) || !StringUtils.hasText(properties.secretKey())) {
            throw new IllegalStateException(
                    "已启用讯飞语音转写，但未配置 zx.insight.lfasr.app-id / zx.insight.lfasr.secret-key");
        }
        RestClient restClient = RestClient.builder().baseUrl(properties.baseUrl()).build();
        return new LfasrClient(properties.appId(), properties.secretKey(), properties.domain(),
                new RestClientLfasrTransport(restClient), properties.pollInterval(), properties.maxPollAttempts());
    }
}
