package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class InsightCapabilityRouterTest {

    private final SampleAiCapabilityInvoker sampleInvoker = new SampleAiCapabilityInvoker();

    @Test
    void fallsBackToSampleWhenNoRealAdapterEnabled() {
        InsightCapabilityRouter router = routerWith();

        AiCapabilityResult result = router.invoke(request("LEARNING_QA"));

        assertThat(result.success()).isTrue();
        assertThat(result.simulated()).isTrue();
        assertThat(result.output()).contains("模拟");
        assertThat(router.simulated()).isTrue();
    }

    @Test
    void routesSupportedCapabilityToRealAdapterAndKeepsOthersOnSample() {
        StubAdapter transcribe = new StubAdapter("SCREENING_TRANSCRIBE");
        StubAdapter chat = new StubAdapter("LEARNING_QA");
        InsightCapabilityRouter router = routerWith(transcribe, chat);

        AiCapabilityResult transcribeResult = router.invoke(request("SCREENING_TRANSCRIBE"));
        AiCapabilityResult chatResult = router.invoke(request("LEARNING_QA"));
        AiCapabilityResult sampleOnly = router.invoke(request("JOB_MATCH"));

        assertThat(transcribeResult.simulated()).isFalse();
        assertThat(transcribeResult.output()).isEqualTo("真实输出：SCREENING_TRANSCRIBE");
        assertThat(chatResult.simulated()).isFalse();
        assertThat(chatResult.output()).isEqualTo("真实输出：LEARNING_QA");
        assertThat(sampleOnly.simulated()).isTrue();
        assertThat(sampleOnly.output()).contains("模拟");
        assertThat(router.simulated()).isFalse();
    }

    @Test
    void ignoresNullCapabilityCodeAndFallsBackToSample() {
        InsightCapabilityRouter router = routerWith(new StubAdapter("LEARNING_QA"));

        AiCapabilityResult result = router.invoke(request(null));

        assertThat(result.simulated()).isTrue();
    }

    private InsightCapabilityRouter routerWith(AiCapabilityPort... adapters) {
        @SuppressWarnings("unchecked")
        ObjectProvider<AiCapabilityPort> provider = mock(ObjectProvider.class);
        when(provider.orderedStream()).thenAnswer(invocation -> Stream.concat(
                Stream.of((AiCapabilityPort) sampleInvoker), Arrays.stream(adapters)));
        return new InsightCapabilityRouter(sampleInvoker, provider);
    }

    private static AiCapabilityRequest request(String capabilityCode) {
        return new AiCapabilityRequest("AI_INVOCATION", "biz-1", capabilityCode, "v1", null, "输入内容");
    }

    private static final class StubAdapter implements AiCapabilityPort {

        private final String capabilityCode;

        private StubAdapter(String capabilityCode) {
            this.capabilityCode = capabilityCode;
        }

        @Override
        public boolean supports(String capabilityCode) {
            return this.capabilityCode.equals(capabilityCode);
        }

        @Override
        public boolean simulated() {
            return false;
        }

        @Override
        public AiCapabilityResult invoke(AiCapabilityRequest request) {
            return AiCapabilityResult.succeeded(false, "真实输出：" + request.capabilityCode());
        }
    }
}
