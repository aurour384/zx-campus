package com.zxcampus.insight.adapter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 通义千问 DashScope OpenAI 兼容 chat/completions 客户端。
 * 仅在 zx.insight.dashscope.enabled=true 时通过配置装配，默认不启用、不发起真实调用。
 * 默认关闭深度思考（enable_thinking=false）以降低延迟；可在配置中开启。
 */
public class DashScopeClient {

    private final RestClient restClient;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final boolean enableThinking;
    private final ObjectMapper objectMapper;

    DashScopeClient(RestClient restClient, String baseUrl, String apiKey, String model, boolean enableThinking) {
        this(restClient, baseUrl, apiKey, model, enableThinking, new ObjectMapper());
    }

    DashScopeClient(RestClient restClient, String baseUrl, String apiKey, String model, boolean enableThinking,
                    ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.enableThinking = enableThinking;
        this.objectMapper = objectMapper;
    }

    public String chat(String systemPrompt, String userPrompt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        List<Map<String, String>> messages = new ArrayList<>();
        if (StringUtils.hasText(systemPrompt)) {
            messages.add(Map.of("role", "system", "content", systemPrompt));
        }
        messages.add(Map.of("role", "user", "content", userPrompt == null ? "" : userPrompt));
        body.put("messages", messages);
        if (!enableThinking) {
            body.put("enable_thinking", false);
        }
        String raw;
        try {
            raw = restClient.post()
                    .uri(baseUrl + "/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(objectMapper.writeValueAsString(body))
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException ex) {
            throw translateHttpError(ex);
        } catch (ResourceAccessException ex) {
            throw new DashScopeException("DASHSCOPE_UNREACHABLE", "无法连接通义千问服务：" + ex.getMessage());
        }
        return extractContent(raw);
    }

    private DashScopeException translateHttpError(RestClientResponseException ex) {
        String fallbackCode = "DASHSCOPE_HTTP_" + ex.getStatusCode().value();
        String fallbackMessage = "通义千问接口返回 HTTP " + ex.getStatusCode().value();
        String responseBody = ex.getResponseBodyAsString();
        if (!StringUtils.hasText(responseBody)) {
            return new DashScopeException(fallbackCode, fallbackMessage);
        }
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            return errorFromRoot(root, fallbackCode, fallbackMessage);
        } catch (RuntimeException ignored) {
            return new DashScopeException(fallbackCode, fallbackMessage);
        }
    }

    private String extractContent(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new DashScopeException("DASHSCOPE_EMPTY_RESPONSE", "通义千问未返回响应内容");
        }
        JsonNode root = objectMapper.readTree(raw);
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.size() == 0) {
            throw errorFromRoot(root, "DASHSCOPE_EMPTY_RESPONSE", "通义千问未返回 choices");
        }
        JsonNode content = choices.get(0).path("message").path("content");
        String text = content.isString() ? content.asString() : null;
        if (!StringUtils.hasText(text)) {
            throw new DashScopeException("DASHSCOPE_EMPTY_RESPONSE", "通义千问返回内容为空");
        }
        return text.trim();
    }

    private static DashScopeException errorFromRoot(JsonNode root, String fallbackCode, String fallbackMessage) {
        JsonNode error = root.path("error");
        String code = fallbackCode;
        String message = fallbackMessage;
        if (error.isObject()) {
            JsonNode errorCode = error.path("code");
            if (errorCode.isString() && StringUtils.hasText(errorCode.asString())) {
                code = "DASHSCOPE_" + errorCode.asString();
            }
            JsonNode errorMessage = error.path("message");
            if (errorMessage.isString() && StringUtils.hasText(errorMessage.asString())) {
                message = errorMessage.asString();
            }
        }
        return new DashScopeException(code, message);
    }
}
