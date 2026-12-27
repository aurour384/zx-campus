package com.zxcampus.insight.adapter;

import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * 组装通义千问客户端：默认开启，配置了 api-key 时创建真实客户端；未配置 api-key 时自动回落样例适配器。
 */
@Configuration
@EnableConfigurationProperties(DashScopeProperties.class)
public class DashScopeClientConfig {

    @Bean
    @ConditionalOnExpression("'${zx.insight.dashscope.enabled:true}' == 'true' and '${zx.insight.dashscope.api-key:}' != ''")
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
