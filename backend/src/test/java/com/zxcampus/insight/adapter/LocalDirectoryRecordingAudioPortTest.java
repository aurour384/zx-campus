package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.zxcampus.insight.port.RecordingAudio;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalDirectoryRecordingAudioPortTest {

    @TempDir
    Path tempDir;

    @Test
    void readsAudioByExactFileName() throws IOException {
        Files.writeString(tempDir.resolve("rec-1.mp3"), "audio-bytes", StandardCharsets.UTF_8);
        LocalDirectoryRecordingAudioPort port = new LocalDirectoryRecordingAudioPort(tempDir.toString());

        Optional<RecordingAudio> audio = port.findAudio("rec-1.mp3");

        assertThat(audio).isPresent();
        assertThat(audio.get().fileName()).isEqualTo("rec-1.mp3");
        assertThat(new String(audio.get().content(), StandardCharsets.UTF_8)).isEqualTo("audio-bytes");
    }

    @Test
    void resolvesExtensionWhenRecordingIdHasNone() throws IOException {
        Files.writeString(tempDir.resolve("rec-2.wav"), "wav-bytes", StandardCharsets.UTF_8);
        LocalDirectoryRecordingAudioPort port = new LocalDirectoryRecordingAudioPort(tempDir.toString());

        Optional<RecordingAudio> audio = port.findAudio("rec-2");

        assertThat(audio).isPresent();
        assertThat(audio.get().fileName()).isEqualTo("rec-2.wav");
    }

    @Test
    void rejectsTraversalAndMissingOrEmptyFiles() throws IOException {
        Files.writeString(tempDir.resolve("empty.mp3"), "", StandardCharsets.UTF_8);
        LocalDirectoryRecordingAudioPort port = new LocalDirectoryRecordingAudioPort(tempDir.toString());

        assertThat(port.findAudio("../outside.mp3")).isEmpty();
        assertThat(port.findAudio("sub/rec.mp3")).isEmpty();
        assertThat(port.findAudio("..")).isEmpty();
        assertThat(port.findAudio(" ")).isEmpty();
        assertThat(port.findAudio(null)).isEmpty();
        assertThat(port.findAudio("missing")).isEmpty();
        assertThat(port.findAudio("empty.mp3")).isEmpty();
    }
}
