package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class LfasrClientTest {

    private static final String APP_ID = "595f23df";
    private static final String SECRET_KEY = "d9f4aa7ea6d94faca62cd88a28fd5234";
    private static final String EXPECTED_SIGNA = "IrrzsJeOFk1NGfJHW6SkHUoN9CU=";
    private static final long TS = 1512041814L;

    private final FakeLfasrTransport transport = new FakeLfasrTransport();
    private final LfasrClient client = new LfasrClient(
            APP_ID, SECRET_KEY, transport, Duration.ZERO, 3,
            new ObjectMapper(), Clock.fixed(Instant.ofEpochSecond(TS), ZoneOffset.UTC));

    @Test
    void signMatchesDocumentedExample() {
        assertThat(LfasrClient.sign(APP_ID, SECRET_KEY, TS)).isEqualTo(EXPECTED_SIGNA);
    }

    @Test
    void transcribeUploadsPollsAndJoinsSentences() {
        transport.resultResponses.add(FakeLfasrTransport.result(3, null, null));
        transport.resultResponses.add(FakeLfasrTransport.result(4, null, orderResult("第一句。", "第二句。")));

        String transcript = client.transcribe("lesson.mp3", new byte[10]);

        assertThat(transcript).isEqualTo("第一句。\n第二句。");
        assertThat(transport.paths).containsExactly("/upload", "/getResult", "/getResult");
        assertThat(transport.uploads).hasSize(1);
        assertThat(transport.uploads.get(0)).hasSize(10);

        assertThat(transport.queries.get(0))
                .containsEntry("appId", APP_ID)
                .containsEntry("ts", String.valueOf(TS))
                .containsEntry("signa", EXPECTED_SIGNA)
                .containsEntry("fileName", "lesson.mp3")
                .containsEntry("fileSize", "10")
                .containsEntry("duration", String.valueOf(LfasrClient.DEFAULT_DURATION_SECONDS))
                .containsEntry("audioMode", "fileStream");
        assertThat(transport.queries)
                .allSatisfy(query -> assertThat(query)
                        .containsEntry("appId", APP_ID)
                        .containsEntry("ts", String.valueOf(TS))
                        .containsEntry("signa", EXPECTED_SIGNA));
        for (int i = 1; i < transport.queries.size(); i++) {
            assertThat(transport.queries.get(i))
                    .containsEntry("orderId", "order-01")
                    .containsEntry("resultType", "transfer");
        }
    }

    @Test
    void wavDurationIsSentInUploadParams() {
        transport.resultResponses.add(FakeLfasrTransport.result(4, null, orderResult("好的。")));

        client.transcribe("lesson.wav", wav(32000, 16000));

        assertThat(transport.queries.get(0))
                .containsEntry("duration", "2")
                .containsEntry("fileSize", String.valueOf(44 + 32000));
    }

    @Test
    void uploadFailureThrowsLfasrExceptionWithErrNo() {
        transport.uploadResponse = FakeLfasrTransport.fail("26625", "预处理服务时长不足");

        assertThatThrownBy(() -> client.transcribe("lesson.mp3", new byte[4]))
                .isInstanceOf(LfasrException.class)
                .hasMessage("预处理服务时长不足")
                .satisfies(ex -> assertThat(((LfasrException) ex).errNo()).isEqualTo(26625));
        assertThat(transport.paths).containsExactly("/upload");
    }

    @Test
    void failedStatusStopsPollingImmediately() {
        transport.resultResponses.add(FakeLfasrTransport.result(-1, 3, null));

        assertThatThrownBy(() -> client.transcribe("lesson.mp3", new byte[4]))
                .isInstanceOf(LfasrException.class)
                .hasMessageContaining("语音转写任务失败")
                .hasMessageContaining("failType=3");
        assertThat(transport.count("/getResult")).isEqualTo(1);
    }

    @Test
    void pollTimeoutFailsAfterMaxPollAttempts() {
        transport.resultResponses.add(FakeLfasrTransport.result(3, null, null));

        assertThatThrownBy(() -> client.transcribe("lesson.mp3", new byte[4]))
                .isInstanceOf(LfasrException.class)
                .hasMessageContaining("超时");
        assertThat(transport.count("/getResult")).isEqualTo(3);
    }

    @Test
    void uploadWithoutOrderIdIsRejected() {
        transport.uploadResponse = FakeLfasrTransport.ok(new LfasrClient.Content(" ", null, null, null));

        assertThatThrownBy(() -> client.transcribe("lesson.mp3", new byte[4]))
                .isInstanceOf(LfasrException.class)
                .hasMessageContaining("orderId");
        assertThat(transport.paths).containsExactly("/upload");
    }

    @Test
    void emptyAudioIsRejected() {
        assertThatThrownBy(() -> client.transcribe("lesson.mp3", new byte[0]))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(transport.paths).isEmpty();
    }

    private static String orderResult(String... lines) {
        ObjectMapper mapper = new ObjectMapper();
        List<Map<String, Object>> lattice = new ArrayList<>();
        for (String line : lines) {
            Map<String, Object> words = new LinkedHashMap<>();
            words.put("cw", List.of(Map.of("w", line)));
            Map<String, Object> ws = new LinkedHashMap<>();
            ws.put("ws", List.of(words));
            Map<String, Object> rt = new LinkedHashMap<>();
            rt.put("rt", List.of(ws));
            Map<String, Object> st = new LinkedHashMap<>();
            st.put("st", rt);
            Map<String, Object> latticeItem = new LinkedHashMap<>();
            latticeItem.put("json_1best", mapper.writeValueAsString(st));
            lattice.add(latticeItem);
        }
        return mapper.writeValueAsString(Map.of("lattice", lattice));
    }

    private static byte[] wav(int dataSize, int byteRate) {
        byte[] audio = new byte[44 + dataSize];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, audio, 0, 4);
        System.arraycopy("WAVE".getBytes(StandardCharsets.US_ASCII), 0, audio, 8, 4);
        System.arraycopy("fmt ".getBytes(StandardCharsets.US_ASCII), 0, audio, 12, 4);
        writeLe(audio, 16, 16);
        writeLe(audio, 20, 1);
        writeLe(audio, 22, 1);
        writeLe(audio, 24, 8000);
        writeLe(audio, 28, byteRate);
        writeLe(audio, 32, 2);
        writeLe(audio, 34, 16);
        System.arraycopy("data".getBytes(StandardCharsets.US_ASCII), 0, audio, 36, 4);
        writeLe(audio, 40, dataSize);
        return audio;
    }

    private static void writeLe(byte[] target, int offset, int value) {
        target[offset] = (byte) (value & 0xFF);
        target[offset + 1] = (byte) ((value >> 8) & 0xFF);
        target[offset + 2] = (byte) ((value >> 16) & 0xFF);
        target[offset + 3] = (byte) ((value >> 24) & 0xFF);
    }
}
