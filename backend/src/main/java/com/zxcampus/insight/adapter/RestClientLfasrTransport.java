package com.zxcampus.insight.adapter;

import java.util.Map;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * 基于 Spring RestClient 的讯飞语音转写 REST 传输实现：表单请求 + 切片 multipart 上传。
 */
final class RestClientLfasrTransport implements LfasrTransport {

    private final RestClient restClient;

    RestClientLfasrTransport(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public LfasrClient.ApiResponse postForm(String path, Map<String, String> params) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        params.forEach(form::add);
        return restClient.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(LfasrClient.ApiResponse.class);
    }

    @Override
    public LfasrClient.ApiResponse postMultipart(
            String path, Map<String, String> params, String fileName, byte[] content) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        params.forEach(form::add);
        form.add("content", new NamedByteArrayResource(content, fileName));
        return restClient.post()
                .uri(path)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(LfasrClient.ApiResponse.class);
    }

    private static final class NamedByteArrayResource extends ByteArrayResource {

        private final String fileName;

        NamedByteArrayResource(byte[] byteArray, String fileName) {
            super(byteArray);
            this.fileName = fileName;
        }

        @Override
        public String getFilename() {
            return fileName;
        }
    }
}
