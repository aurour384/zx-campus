package com.zxcampus.insight.adapter;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * 组装讯飞语音转写客户端：默认开启，配置了 app-id/secret-key 时创建真实客户端；未配置凭证时自动回落样例适配器。
 */
@Configuration
@EnableConfigurationProperties(LfasrProperties.class)
public class LfasrClientConfig {

    @Bean
    @ConditionalOnExpression("'${zx.insight.lfasr.enabled:true}' == 'true' and '${zx.insight.lfasr.app-id:}' != '' and '${zx.insight.lfasr.secret-key:}' != ''")
    public LfasrClient lfasrClient(LfasrProperties properties) {
        if (!StringUtils.hasText(properties.appId()) || !StringUtils.hasText(properties.secretKey())) {
            throw new IllegalStateException(
                    "已启用讯飞语音转写，但未配置 zx.insight.lfasr.app-id / zx.insight.lfasr.secret-key");
        }
        RestClient restClient = RestClient.builder().build();
        return new LfasrClient(properties.appId(), properties.secretKey(),
                new RestClientLfasrTransport(restClient, properties.baseUrl()),
                properties.pollInterval(), properties.maxPollAttempts());
    }
}
