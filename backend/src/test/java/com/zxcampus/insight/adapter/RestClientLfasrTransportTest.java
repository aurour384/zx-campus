package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class RestClientLfasrTransportTest {

    private static final String BASE_URL = "https://raasr.xfyun.cn/v2/api";

    @Test
    void uploadPostsRawAudioWithQueryParams() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(containsString(BASE_URL + "/upload?")))
                .andExpect(method(HttpMethod.POST))
                .andExpect(queryParam("appId", "595f23df"))
                .andExpect(queryParam("fileName", "lesson.mp3"))
                .andExpect(queryParam("fileSize", "4"))
                .andExpect(queryParam("duration", "1"))
                .andExpect(queryParam("audioMode", "fileStream"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_OCTET_STREAM))
                .andExpect(content().bytes(new byte[]{1, 2, 3, 4}))
                .andRespond(withSuccess(
                        "{\"code\":\"000000\",\"descInfo\":\"success\","
                                + "\"content\":{\"orderId\":\"order-01\",\"taskEstimateTime\":12}}",
                        MediaType.APPLICATION_JSON));

        Map<String, String> params = new LinkedHashMap<>();
        params.put("appId", "595f23df");
        params.put("ts", "1512041814");
        params.put("signa", "IrrzsJeOFk1NGfJHW6SkHUoN9CU=");
        params.put("fileName", "lesson.mp3");
        params.put("fileSize", "4");
        params.put("duration", "1");
        params.put("audioMode", "fileStream");

        RestClientLfasrTransport transport = new RestClientLfasrTransport(builder.build(), BASE_URL);
        LfasrClient.ApiResponse response = transport.upload("/upload", params, new byte[]{1, 2, 3, 4});

        assertThat(response.succeeded()).isTrue();
        assertThat(response.code()).isEqualTo("000000");
        assertThat(response.content().orderId()).isEqualTo("order-01");
        assertThat(response.content().taskEstimateTime()).isEqualTo(12);
        server.verify();
    }

    @Test
    void getResultPostsJsonWithQueryParamsAndParsesOrderResult() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(containsString(BASE_URL + "/getResult?")))
                .andExpect(method(HttpMethod.POST))
                .andExpect(queryParam("orderId", "order-01"))
                .andExpect(queryParam("resultType", "transfer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string("{}"))
                .andRespond(withSuccess(
                        "{\"code\":\"000000\",\"descInfo\":\"success\","
                                + "\"content\":{\"orderInfo\":{\"status\":4,\"failType\":null},"
                                + "\"orderResult\":\"{\\\"lattice\\\":[]}\"}}",
                        MediaType.APPLICATION_JSON));

        Map<String, String> params = new LinkedHashMap<>();
        params.put("appId", "595f23df");
        params.put("ts", "1512041814");
        params.put("signa", "IrrzsJeOFk1NGfJHW6SkHUoN9CU=");
        params.put("orderId", "order-01");
        params.put("resultType", "transfer");

        RestClientLfasrTransport transport = new RestClientLfasrTransport(builder.build(), BASE_URL);
        LfasrClient.ApiResponse response = transport.getResult("/getResult", params);

        assertThat(response.succeeded()).isTrue();
        assertThat(response.content().orderInfo().status()).isEqualTo(4);
        assertThat(response.content().orderResult()).isEqualTo("{\"lattice\":[]}");
        server.verify();
    }

    @Test
    void queryValuesEncodePlusSlashAndEquals() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(containsString("/upload?signa=abc%2Bdef%2Fghi%3D&fileName=a+b.mp3")))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"code\":\"000000\",\"descInfo\":\"success\","
                                + "\"content\":{\"orderId\":\"order-01\"}}",
                        MediaType.APPLICATION_JSON));

        Map<String, String> params = new LinkedHashMap<>();
        params.put("signa", "abc+def/ghi=");
        params.put("fileName", "a b.mp3");

        RestClientLfasrTransport transport = new RestClientLfasrTransport(builder.build(), BASE_URL);
        LfasrClient.ApiResponse response = transport.upload("/upload", params, new byte[]{1});

        assertThat(response.succeeded()).isTrue();
        server.verify();
    }
}
