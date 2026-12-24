package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class DashScopeClientTest {

    private static final String BASE_URL = "https://dashscope.test/compatible-mode/v1";

    @Test
    void sendsOpenAiCompatibleChatRequestAndReturnsContent() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        DashScopeClient client = new DashScopeClient(builder.build(), BASE_URL, "sk-test", "qwen3.8-flash", false);
        server.expect(requestTo(BASE_URL + "/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer sk-test"))
                .andExpect(jsonPath("$.model").value("qwen3.8-flash"))
                .andExpect(jsonPath("$.enable_thinking").value(false))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[0].content").value("系统提示"))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.messages[1].content").value("你好"))
                .andRespond(withSuccess(
                        "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\" 真实回答 \"}}]}",
                        MediaType.APPLICATION_JSON));

        String output = client.chat("系统提示", "你好");

        assertThat(output).isEqualTo("真实回答");
        server.verify();
    }

    @Test
    void omitsThinkingSwitchWhenEnabled() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        DashScopeClient client = new DashScopeClient(builder.build(), BASE_URL, "sk-test", "qwen3.8-flash", true);
        server.expect(requestTo(BASE_URL + "/chat/completions"))
                .andExpect(jsonPath("$.enable_thinking").doesNotExist())
                .andRespond(withSuccess(
                        "{\"choices\":[{\"message\":{\"content\":\"回答\"}}]}", MediaType.APPLICATION_JSON));

        assertThat(client.chat("系统", "问题")).isEqualTo("回答");
        server.verify();
    }

    @Test
    void mapsHttpErrorBodyToDashScopeException() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        DashScopeClient client = new DashScopeClient(builder.build(), BASE_URL, "bad-key", "qwen3.8-flash", false);
        server.expect(requestTo(BASE_URL + "/chat/completions"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"Invalid API-key provided.\",\"code\":\"invalid_api_key\"}}"));

        assertThatThrownBy(() -> client.chat("系统", "问题"))
                .isInstanceOf(DashScopeException.class)
                .satisfies(ex -> {
                    DashScopeException dashScope = (DashScopeException) ex;
                    assertThat(dashScope.code()).isEqualTo("DASHSCOPE_invalid_api_key");
                    assertThat(dashScope.getMessage()).isEqualTo("Invalid API-key provided.");
                });
    }

    @Test
    void emptyChoicesFailWithExplicitCode() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        DashScopeClient client = new DashScopeClient(builder.build(), BASE_URL, "sk-test", "qwen3.8-flash", false);
        server.expect(requestTo(BASE_URL + "/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.chat("系统", "问题"))
                .isInstanceOf(DashScopeException.class)
                .satisfies(ex -> assertThat(((DashScopeException) ex).code()).isEqualTo("DASHSCOPE_EMPTY_RESPONSE"));
    }
}
