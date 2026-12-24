package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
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
            APP_ID, SECRET_KEY, "edu", transport, Duration.ZERO, 3, 4,
            new ObjectMapper(), Clock.fixed(Instant.ofEpochSecond(TS), ZoneOffset.UTC));

    @Test
    void signMatchesDocumentedExample() {
        assertThat(LfasrClient.sign(APP_ID, SECRET_KEY, TS)).isEqualTo(EXPECTED_SIGNA);
    }

    @Test
    void transcribeSlicesUploadsPollsAndJoinsSentences() {
        transport.progressResponses.add(FakeLfasrTransport.ok("{\"desc\":\"音频转写中\",\"status\":3}"));
        transport.progressResponses.add(FakeLfasrTransport.ok("{\"desc\":\"转写结果上传完成\",\"status\":9}"));
        transport.resultResponse = FakeLfasrTransport.ok(
                "[{\"bg\":\"0\",\"ed\":\"1000\",\"onebest\":\"第一句。\",\"speaker\":\"0\"},"
                        + "{\"bg\":\"1000\",\"ed\":\"2000\",\"onebest\":\"第二句。\",\"speaker\":\"0\"}]");

        String transcript = client.transcribe("lesson.mp3", new byte[10]);

        assertThat(transcript).isEqualTo("第一句。\n第二句。");
        assertThat(transport.paths).containsExactly(
                "/prepare", "/upload", "/upload", "/upload", "/merge",
                "/getProgress", "/getProgress", "/getResult");
        assertThat(transport.sliceIds()).containsExactly("aaaaaaaaaa", "aaaaaaaaab", "aaaaaaaaac");
        assertThat(transport.uploadedSlices.stream().map(bytes -> bytes.length).toList())
                .containsExactly(4, 4, 2);
        assertThat(transport.fileNames).containsExactly("slice-aaaaaaaaaa", "slice-aaaaaaaaab", "slice-aaaaaaaaac");

        Map<String, String> prepare = transport.forms.get(0);
        assertThat(prepare)
                .containsEntry("app_id", APP_ID)
                .containsEntry("ts", String.valueOf(TS))
                .containsEntry("signa", EXPECTED_SIGNA)
                .containsEntry("file_name", "lesson.mp3")
                .containsEntry("file_len", "10")
                .containsEntry("slice_num", "3")
                .containsEntry("lfasr_type", "0")
                .containsEntry("pd", "edu")
                .containsEntry("language", "cn");
        assertThat(transport.forms)
                .allSatisfy(form -> assertThat(form)
                        .containsEntry("app_id", APP_ID)
                        .containsEntry("ts", String.valueOf(TS))
                        .containsEntry("signa", EXPECTED_SIGNA));
        for (int i = 1; i < transport.forms.size(); i++) {
            assertThat(transport.forms.get(i)).containsEntry("task_id", "task-01");
        }
    }

    @Test
    void prepareFailureThrowsLfasrExceptionWithErrNo() {
        transport.prepareResponse = FakeLfasrTransport.fail(26601, "非法应用信息");

        assertThatThrownBy(() -> client.transcribe("lesson.mp3", new byte[4]))
                .isInstanceOf(LfasrException.class)
                .hasMessage("非法应用信息")
                .satisfies(ex -> assertThat(((LfasrException) ex).errNo()).isEqualTo(26601));
        assertThat(transport.paths).containsExactly("/prepare");
    }

    @Test
    void failedProgressStopsPollingImmediately() {
        transport.progressResponses.add(FakeLfasrTransport.ok("{\"desc\":\"音频格式转换失败\",\"status\":-1}"));

        assertThatThrownBy(() -> client.transcribe("lesson.mp3", new byte[4]))
                .isInstanceOf(LfasrException.class)
                .hasMessageContaining("语音转写任务失败")
                .hasMessageContaining("音频格式转换失败");
        assertThat(transport.count("/getProgress")).isEqualTo(1);
        assertThat(transport.count("/getResult")).isZero();
    }

    @Test
    void pollTimeoutFailsAfterMaxPollAttempts() {
        transport.progressResponses.add(FakeLfasrTransport.ok("{\"desc\":\"音频转写中\",\"status\":3}"));

        assertThatThrownBy(() -> client.transcribe("lesson.mp3", new byte[4]))
                .isInstanceOf(LfasrException.class)
                .hasMessageContaining("超时");
        assertThat(transport.count("/getProgress")).isEqualTo(3);
        assertThat(transport.count("/getResult")).isZero();
    }

    @Test
    void emptyAudioIsRejected() {
        assertThatThrownBy(() -> client.transcribe("lesson.mp3", new byte[0]))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(transport.paths).isEmpty();
    }
}
