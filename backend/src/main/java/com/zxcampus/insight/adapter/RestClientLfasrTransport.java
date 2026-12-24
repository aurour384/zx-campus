package com.zxcampus.insight.adapter;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * 基于 Spring RestClient 的讯飞语音转写（LFASR v2）传输实现：
 * upload 以 application/octet-stream 上传音频、getResult 以空 JSON 请求体轮询，鉴权参数走 query string。
 * query 值手动做 URL 编码：signa 为 Base64，含 + / =，交给 UriBuilder 时 + 不会被编码，服务端会验签失败。
 */
final class RestClientLfasrTransport implements LfasrTransport {

    private final RestClient restClient;
    private final String baseUrl;

    RestClientLfasrTransport(RestClient restClient, String baseUrl) {
        this.restClient = restClient;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Override
    public LfasrClient.ApiResponse upload(String path, Map<String, String> queryParams, byte[] content) {
        return restClient.post()
                .uri(buildUri(path, queryParams))
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(content)
                .retrieve()
                .body(LfasrClient.ApiResponse.class);
    }

    @Override
    public LfasrClient.ApiResponse getResult(String path, Map<String, String> queryParams) {
        return restClient.post()
                .uri(buildUri(path, queryParams))
                .contentType(MediaType.APPLICATION_JSON)
                .body("{}")
                .retrieve()
                .body(LfasrClient.ApiResponse.class);
    }

    private URI buildUri(String path, Map<String, String> queryParams) {
        String normalizedPath = path.startsWith("/") ? path : "/" + path;
        String query = queryParams.entrySet().stream()
                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .collect(Collectors.joining("&"));
        String url = baseUrl + normalizedPath + (query.isEmpty() ? "" : "?" + query);
        return URI.create(url);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
