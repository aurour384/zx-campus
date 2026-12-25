package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

class DashScopeAiCapabilityInvokerTest {

    private final SampleAiCapabilityInvoker sampleInvoker = new SampleAiCapabilityInvoker();

    @Test
    void supportsTextCapabilitiesButNotTranscription() {
        DashScopeAiCapabilityInvoker invoker =
                new DashScopeAiCapabilityInvoker(sampleInvoker, mock(DashScopeClient.class));

        assertThat(invoker.supports("LEARNING_QA")).isTrue();
        assertThat(invoker.supports("RECORDING_EVALUATION")).isTrue();
        assertThat(invoker.supports("SK-01")).isTrue();
        assertThat(invoker.supports("SCREENING_TRANSCRIBE")).isFalse();
        assertThat(invoker.supports(null)).isFalse();
        assertThat(invoker.supports(" ")).isFalse();
        assertThat(invoker.simulated()).isFalse();
    }

    @Test
    void invokeReturnsRealModelOutput() {
        DashScopeClient client = mock(DashScopeClient.class);
        when(client.chat(anyString(), anyString())).thenReturn("真实模型回答");
        DashScopeAiCapabilityInvoker invoker = new DashScopeAiCapabilityInvoker(sampleInvoker, client);

        AiCapabilityResult result = invoker.invoke(new AiCapabilityRequest(
                "LEARNING_ASSIST", "3001:QA", "LEARNING_QA", "v1.0",
                "materials:lesson.txt", "什么是依赖注入？"));

        assertThat(result.success()).isTrue();
        assertThat(result.simulated()).isFalse();
        assertThat(result.output()).isEqualTo("真实模型回答");
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(client).chat(anyString(), prompt.capture());
        assertThat(prompt.getValue())
                .contains("LEARNING_QA@v1.0")
                .contains("lesson.txt")
                .contains("什么是依赖注入？")
                .contains("不要编造");
    }

    @Test
    void courseDraftPromptRequestsStrictItemsJsonAndLessonReviewHasDedicatedInstruction() {
        DashScopeClient client = mock(DashScopeClient.class);
        when(client.chat(anyString(), anyString())).thenReturn("{\"items\":[]}");
        DashScopeAiCapabilityInvoker invoker = new DashScopeAiCapabilityInvoker(sampleInvoker, client);

        invoker.invoke(new AiCapabilityRequest(
                "WORKFLOW_RUN", "DRAFT-1", "COURSE_OUTLINE_DRAFT", "v1", "v1",
                "{\"versionCode\":\"DRAFT-1\",\"name\":\"AI 草案联调样例\",\"topicHints\":[\"登录鉴权\",\"排课冲突\"]}"));
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(client).chat(anyString(), prompt.capture());
        assertThat(prompt.getValue())
                .contains("COURSE_OUTLINE_DRAFT@v1")
                .contains("\"items\"")
                .contains("parentIndex")
                .contains("STAGE|TOPIC|CHAPTER|LESSON")
                .contains("登录鉴权");

        invoker.invoke(new AiCapabilityRequest(
                "LESSON_PLAN", "prep-1", "LESSON_PLAN_REVIEW", "v1", "v1", "教案内容"));
        ArgumentCaptor<String> reviewPrompt = ArgumentCaptor.forClass(String.class);
        verify(client, org.mockito.Mockito.times(2)).chat(anyString(), reviewPrompt.capture());
        assertThat(reviewPrompt.getValue()).contains("评审意见").contains("不虚构");
    }

    @Test
    void transcribeFallsBackToSample() {
        DashScopeClient client = mock(DashScopeClient.class);
        DashScopeAiCapabilityInvoker invoker = new DashScopeAiCapabilityInvoker(sampleInvoker, client);

        AiCapabilityResult result = invoker.invoke(new AiCapabilityRequest(
                "RECORDING_TRANSCRIPT", "rec-01", "SCREENING_TRANSCRIBE", "v1.0", "session-01", "教学目标"));

        assertThat(result.success()).isTrue();
        assertThat(result.simulated()).isTrue();
        assertThat(result.output()).contains("模拟");
        verifyNoInteractions(client);
    }

    @Test
    void dashScopeFailureMapsToErrorCode() {
        DashScopeClient client = mock(DashScopeClient.class);
        when(client.chat(anyString(), anyString()))
                .thenThrow(new DashScopeException("DASHSCOPE_HTTP_401", "Invalid API-key provided."));
        DashScopeAiCapabilityInvoker invoker = new DashScopeAiCapabilityInvoker(sampleInvoker, client);

        AiCapabilityResult result = invoker.invoke(new AiCapabilityRequest(
                "AI_INVOCATION", "biz-1", "LEARNING_QA", "v1", null, "问题"));

        assertThat(result.success()).isFalse();
        assertThat(result.simulated()).isFalse();
        assertThat(result.errorCode()).isEqualTo("DASHSCOPE_HTTP_401");
        assertThat(result.errorMessage()).isEqualTo("Invalid API-key provided.");
    }

    @Test
    void unexpectedFailureUsesGenericErrorCode() {
        DashScopeClient client = mock(DashScopeClient.class);
        when(client.chat(anyString(), anyString())).thenThrow(new IllegalStateException("boom"));
        DashScopeAiCapabilityInvoker invoker = new DashScopeAiCapabilityInvoker(sampleInvoker, client);

        AiCapabilityResult result = invoker.invoke(new AiCapabilityRequest(
                "AI_INVOCATION", "biz-1", "LEARNING_QA", "v1", null, "问题"));

        assertThat(result.success()).isFalse();
        assertThat(result.simulated()).isFalse();
        assertThat(result.errorCode()).isEqualTo("DASHSCOPE_ERROR");
        assertThat(result.errorMessage()).contains("boom");
    }

    @Test
    void routerCombinesDashScopeAndTranscriptionAdapters() {
        DashScopeClient client = mock(DashScopeClient.class);
        when(client.chat(anyString(), anyString())).thenReturn("真实模型回答");
        DashScopeAiCapabilityInvoker dashScope = new DashScopeAiCapabilityInvoker(sampleInvoker, client);
        AiCapabilityPort transcribeStub = new AiCapabilityPort() {
            @Override
            public boolean supports(String capabilityCode) {
                return "SCREENING_TRANSCRIBE".equals(capabilityCode);
            }

            @Override
            public boolean simulated() {
                return false;
            }

            @Override
            public AiCapabilityResult invoke(AiCapabilityRequest request) {
                return AiCapabilityResult.succeeded(false, "真实转写内容");
            }
        };
        @SuppressWarnings("unchecked")
        ObjectProvider<AiCapabilityPort> provider = mock(ObjectProvider.class);
        when(provider.orderedStream()).thenAnswer(invocation -> Stream.concat(
                Stream.of((AiCapabilityPort) sampleInvoker), Arrays.stream(new AiCapabilityPort[]{transcribeStub, dashScope})));
        InsightCapabilityRouter router = new InsightCapabilityRouter(sampleInvoker, provider);

        AiCapabilityResult chatResult = router.invoke(new AiCapabilityRequest(
                "LEARNING_ASSIST", "3001:QA", "LEARNING_QA", "v1.0", null, "问题"));
        AiCapabilityResult transcribeResult = router.invoke(new AiCapabilityRequest(
                "RECORDING_TRANSCRIPT", "rec-01", "SCREENING_TRANSCRIBE", "v1.0", null, "教学目标"));

        assertThat(chatResult.output()).isEqualTo("真实模型回答");
        assertThat(chatResult.simulated()).isFalse();
        assertThat(transcribeResult.output()).isEqualTo("真实转写内容");
        assertThat(transcribeResult.simulated()).isFalse();
        assertThat(router.simulated()).isFalse();
    }
}
