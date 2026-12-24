package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class RestClientLfasrTransportTest {

    @Test
    void postFormSendsUrlEncodedParamsAndParsesResponse() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://raasr.xfyun.cn/api");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://raasr.xfyun.cn/api/prepare"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().string(containsString("app_id=595f23df")))
                .andExpect(content().string(containsString("ts=1512041814")))
                .andRespond(withSuccess(
                        "{\"ok\":0,\"err_no\":0,\"failed\":null,\"data\":\"task-01\"}",
                        MediaType.APPLICATION_JSON));

        RestClientLfasrTransport transport = new RestClientLfasrTransport(builder.build());
        LfasrClient.ApiResponse response = transport.postForm(
                "/prepare", Map.of("app_id", "595f23df", "ts", "1512041814"));

        assertThat(response.ok()).isZero();
        assertThat(response.errNo()).isZero();
        assertThat(response.data()).isEqualTo("task-01");
        server.verify();
    }

    @Test
    void postMultipartUploadsSliceAsFilePart() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://raasr.xfyun.cn/api");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://raasr.xfyun.cn/api/upload"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
                .andExpect(content().string(containsString("name=\"task_id\"")))
                .andExpect(content().string(containsString("name=\"slice_id\"")))
                .andExpect(content().string(containsString("filename=\"slice-aaaaaaaaaa\"")))
                .andRespond(withSuccess("{\"ok\":0,\"err_no\":0}", MediaType.APPLICATION_JSON));

        RestClientLfasrTransport transport = new RestClientLfasrTransport(builder.build());
        LfasrClient.ApiResponse response = transport.postMultipart(
                "/upload", Map.of("task_id", "task-01", "slice_id", "aaaaaaaaaa"),
                "slice-aaaaaaaaaa", new byte[]{1, 2, 3, 4});

        assertThat(response.succeeded()).isTrue();
        server.verify();
    }
}
