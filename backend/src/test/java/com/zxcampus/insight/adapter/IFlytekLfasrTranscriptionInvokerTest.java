package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import com.zxcampus.insight.port.RecordingAudio;
import com.zxcampus.insight.port.RecordingAudioPort;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class IFlytekLfasrTranscriptionInvokerTest {

    private final SampleAiCapabilityInvoker sampleInvoker = new SampleAiCapabilityInvoker();
    private final FakeLfasrTransport transport = new FakeLfasrTransport();
    private final LfasrClient client = new LfasrClient(
            "app-id-test", "secret-test", transport, Duration.ZERO, 3,
            new ObjectMapper(), Clock.fixed(Instant.ofEpochSecond(1700000000L), ZoneOffset.UTC));

    @Test
    void nonTranscribeCapabilityStillDelegatesToSample() {
        IFlytekLfasrTranscriptionInvoker invoker =
                new IFlytekLfasrTranscriptionInvoker(sampleInvoker, client, recordingId -> Optional.empty());

        AiCapabilityResult result = invoker.invoke(evaluationRequest());

        assertThat(result.success()).isTrue();
        assertThat(result.simulated()).isTrue();
        assertThat(result.output()).contains("模拟");
        assertThat(transport.paths).isEmpty();
    }

    @Test
    void missingAudioFailsWithoutCallingLfasr() {
        IFlytekLfasrTranscriptionInvoker invoker =
                new IFlytekLfasrTranscriptionInvoker(sampleInvoker, client, recordingId -> Optional.empty());

        AiCapabilityResult result = invoker.invoke(transcribeRequest());

        assertThat(result.success()).isFalse();
        assertThat(result.simulated()).isFalse();
        assertThat(result.errorCode()).isEqualTo("LFASR_AUDIO_UNAVAILABLE");
        assertThat(transport.paths).isEmpty();
    }

    @Test
    void transcribeCallsLfasrAndReturnsRealTranscript() {
        transport.resultResponses.add(FakeLfasrTransport.result(4, null, orderResult("真实转写内容。")));
        RecordingAudioPort audioPort = recordingId -> Optional.of(
                new RecordingAudio("lesson.mp3", "audio-bytes".getBytes(StandardCharsets.UTF_8)));
        IFlytekLfasrTranscriptionInvoker invoker =
                new IFlytekLfasrTranscriptionInvoker(sampleInvoker, client, audioPort);

        AiCapabilityResult result = invoker.invoke(transcribeRequest());

        assertThat(result.success()).isTrue();
        assertThat(result.simulated()).isFalse();
        assertThat(result.output()).isEqualTo("真实转写内容。");
        assertThat(transport.paths).containsExactly("/upload", "/getResult");
        assertThat(transport.queries.get(0)).containsEntry("fileName", "lesson.mp3");
    }

    @Test
    void lfasrFailureMapsToErrorCode() {
        transport.uploadResponse = FakeLfasrTransport.fail("26625", "预处理服务时长不足");
        RecordingAudioPort audioPort = recordingId -> Optional.of(
                new RecordingAudio("lesson.mp3", new byte[]{1, 2, 3}));
        IFlytekLfasrTranscriptionInvoker invoker =
                new IFlytekLfasrTranscriptionInvoker(sampleInvoker, client, audioPort);

        AiCapabilityResult result = invoker.invoke(transcribeRequest());

        assertThat(result.success()).isFalse();
        assertThat(result.simulated()).isFalse();
        assertThat(result.errorCode()).isEqualTo("LFASR_26625");
        assertThat(result.errorMessage()).isEqualTo("预处理服务时长不足");
    }

    @Test
    void invokerReportsNotSimulated() {
        IFlytekLfasrTranscriptionInvoker invoker =
                new IFlytekLfasrTranscriptionInvoker(sampleInvoker, client, recordingId -> Optional.empty());

        assertThat(invoker.simulated()).isFalse();
    }

    private static String orderResult(String... lines) {
        ObjectMapper mapper = new ObjectMapper();
        List<Map<String, Object>> lattice = new java.util.ArrayList<>();
        for (String line : lines) {
            Map<String, Object> cw = new LinkedHashMap<>();
            cw.put("w", line);
            Map<String, Object> ws = new LinkedHashMap<>();
            ws.put("ws", List.of(Map.of("cw", List.of(cw))));
            Map<String, Object> rt = new LinkedHashMap<>();
            rt.put("rt", List.of(ws));
            Map<String, Object> st = new LinkedHashMap<>();
            st.put("st", rt);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("json_1best", mapper.writeValueAsString(st));
            lattice.add(item);
        }
        return mapper.writeValueAsString(Map.of("lattice", lattice));
    }

    private static AiCapabilityRequest transcribeRequest() {
        return new AiCapabilityRequest("RECORDING_TRANSCRIPT", "rec-01", "SCREENING_TRANSCRIBE",
                "v1.0", "session-01", "教学目标");
    }

    private static AiCapabilityRequest evaluationRequest() {
        return new AiCapabilityRequest("RECORDING_EVALUATION", "rec-01", "RECORDING_EVALUATION",
                "v1.0", "v1.0", "转写文本");
    }
}
