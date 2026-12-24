package com.zxcampus.insight.adapter;

import com.zxcampus.insight.port.RecordingAudio;
import com.zxcampus.insight.port.RecordingAudioPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/**
 * 本地目录版录屏音频读取（仅开发/联调连通性验证用，由 ZX_LFASR_LOCAL_AUDIO_DIR 指向目录）。
 * 正式环境的录屏文件由平台模块（丁）按 recordingId 提供，本适配器不得在生产启用。
 */
@Component
@ConditionalOnExpression("'${zx.insight.lfasr.local-audio-dir:}'.trim().length() > 0")
public class LocalDirectoryRecordingAudioPort implements RecordingAudioPort {

    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9._-]+");
    private static final List<String> FALLBACK_EXTENSIONS = List.of(".mp3", ".wav", ".m4a", ".aac", ".flac");

    private final Path directory;

    public LocalDirectoryRecordingAudioPort(@Value("${zx.insight.lfasr.local-audio-dir}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    @Override
    public Optional<RecordingAudio> findAudio(String recordingId) {
        if (recordingId == null || recordingId.isBlank()) {
            return Optional.empty();
        }
        String id = recordingId.trim();
        if (!SAFE_ID.matcher(id).matches() || id.equals(".") || id.equals("..")) {
            return Optional.empty();
        }
        for (Path candidate : candidates(id)) {
            if (!Files.isRegularFile(candidate)) {
                continue;
            }
            try {
                byte[] content = Files.readAllBytes(candidate);
                if (content.length > 0) {
                    return Optional.of(new RecordingAudio(candidate.getFileName().toString(), content));
                }
            } catch (IOException ex) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private List<Path> candidates(String id) {
        List<Path> results = new ArrayList<>();
        addIfInside(results, id);
        for (String extension : FALLBACK_EXTENSIONS) {
            addIfInside(results, id + extension);
        }
        return results;
    }

    private void addIfInside(List<Path> results, String fileName) {
        Path candidate = directory.resolve(fileName).normalize();
        if (candidate.startsWith(directory)) {
            results.add(candidate);
        }
    }
}
