package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class IFlytekLfasrTranscriptionInvokerWiringTest {

    private final ApplicationContextRunner baseRunner = new ApplicationContextRunner()
            .withUserConfiguration(
                    LfasrClientConfig.class,
                    IFlytekLfasrTranscriptionInvoker.class,
                    InsightCapabilityRouter.class,
                    SampleAiCapabilityInvoker.class);

    @Test
    void contextStartsWithLfasrEnabledAndTranscribeUsesRealAdapter() {
        baseRunner
                .withPropertyValues(
                        "zx.insight.lfasr.enabled=true",
                        "zx.insight.lfasr.app-id=test-app-id",
                        "zx.insight.lfasr.secret-key=test-secret-key")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(IFlytekLfasrTranscriptionInvoker.class);
                    AiCapabilityPort port = context.getBean(AiCapabilityPort.class);
                    assertThat(port).isInstanceOf(InsightCapabilityRouter.class);

                    AiCapabilityResult transcribe = port.invoke(new AiCapabilityRequest(
                            "RECORDING_TRANSCRIPT", "rec-no-audio", "SCREENING_TRANSCRIBE", "v1.0",
                            "session-01", "教学目标"));
                    assertThat(transcribe.success()).isFalse();
                    assertThat(transcribe.simulated()).isFalse();
                    assertThat(transcribe.errorCode()).isEqualTo("LFASR_AUDIO_UNAVAILABLE");

                    AiCapabilityResult evaluation = port.invoke(new AiCapabilityRequest(
                            "RECORDING_EVALUATION", "rec-01", "RECORDING_EVALUATION", "v1.0",
                            "session-01", "转写文本"));
                    assertThat(evaluation.success()).isTrue();
                    assertThat(evaluation.simulated()).isTrue();
                });
    }

    @Test
    void lfasrDisabledKeepsSampleAdapterOnly() {
        baseRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(IFlytekLfasrTranscriptionInvoker.class);
            AiCapabilityPort port = context.getBean(AiCapabilityPort.class);

            AiCapabilityResult transcribe = port.invoke(new AiCapabilityRequest(
                    "RECORDING_TRANSCRIPT", "rec-01", "SCREENING_TRANSCRIBE", "v1.0",
                    "session-01", "教学目标"));
            assertThat(transcribe.success()).isTrue();
            assertThat(transcribe.simulated()).isTrue();
        });
    }
}
