package com.zxcampus.insight.adapter;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import tools.jackson.databind.ObjectMapper;

/**
 * 讯飞「语音转写（LFASR）」REST 客户端（对应 SDK Java_lfasr4.5_23029f63 的同一组接口）：
 * prepare → upload（切片，单片不超过 10M）→ merge → getProgress 轮询 → getResult。
 * 签名：Base64(HmacSHA1(MD5(appid + ts), secretKey))，ts 为秒级时间戳。
 * 仅在 zx.insight.lfasr.enabled=true 时通过配置装配，默认不启用、不发起真实调用。
 */
public class LfasrClient {

    static final int SLICE_SIZE_BYTES = 10 * 1024 * 1024;
    static final int STATUS_RESULT_UPLOADED = 9;
    static final int STATUS_FAILED = -1;

    private final String appId;
    private final String secretKey;
    private final String domain;
    private final LfasrTransport transport;
    private final Duration pollInterval;
    private final int maxPollAttempts;
    private final int sliceSizeBytes;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    LfasrClient(String appId, String secretKey, String domain, LfasrTransport transport,
                Duration pollInterval, int maxPollAttempts) {
        this(appId, secretKey, domain, transport, pollInterval, maxPollAttempts,
                SLICE_SIZE_BYTES, new ObjectMapper(), Clock.systemUTC());
    }

    LfasrClient(String appId, String secretKey, String domain, LfasrTransport transport,
                Duration pollInterval, int maxPollAttempts, int sliceSizeBytes,
                ObjectMapper objectMapper, Clock clock) {
        this.appId = appId;
        this.secretKey = secretKey;
        this.domain = domain;
        this.transport = transport;
        this.pollInterval = pollInterval;
        this.maxPollAttempts = maxPollAttempts;
        this.sliceSizeBytes = sliceSizeBytes;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public String transcribe(String fileName, byte[] audio) {
        if (audio == null || audio.length == 0) {
            throw new IllegalArgumentException("录屏音频内容不能为空");
        }
        String effectiveName = fileName == null || fileName.isBlank() ? "recording.mp3" : fileName.trim();
        List<byte[]> slices = slice(audio);
        String taskId = prepare(effectiveName, audio.length, slices.size());
        SliceIdGenerator sliceIds = new SliceIdGenerator();
        for (byte[] slice : slices) {
            upload(taskId, sliceIds.getNextSliceId(), slice);
        }
        merge(taskId);
        awaitResult(taskId);
        return getResult(taskId);
    }

    private String prepare(String fileName, int fileLength, int sliceNum) {
        Map<String, String> params = authParams();
        params.put("file_name", fileName);
        params.put("file_len", String.valueOf(fileLength));
        params.put("slice_num", String.valueOf(sliceNum));
        params.put("lfasr_type", "0");
        params.put("has_participle", "false");
        params.put("pd", domain);
        params.put("language", "cn");
        ApiResponse response = postForm("/prepare", params);
        String taskId = response.data();
        if (taskId == null || taskId.isBlank()) {
            throw new LfasrException(null, "语音转写预处理未返回任务ID");
        }
        return taskId;
    }

    private void upload(String taskId, String sliceId, byte[] slice) {
        Map<String, String> params = authParams();
        params.put("task_id", taskId);
        params.put("slice_id", sliceId);
        ensureSuccess(transport.postMultipart("/upload", params, "slice-" + sliceId, slice), "上传音频切片");
    }

    private void merge(String taskId) {
        postForm("/merge", taskParams(taskId));
    }

    private void awaitResult(String taskId) {
        for (int attempt = 1; attempt <= maxPollAttempts; attempt++) {
            ApiResponse response = postForm("/getProgress", taskParams(taskId));
            Progress progress = parseProgress(response.data());
            if (progress.status() == STATUS_RESULT_UPLOADED) {
                return;
            }
            if (progress.status() == STATUS_FAILED) {
                String desc = progress.desc() == null ? "转写失败" : progress.desc();
                throw new LfasrException(null, "语音转写任务失败：" + desc);
            }
            if (attempt < maxPollAttempts) {
                sleep(pollInterval);
            }
        }
        throw new LfasrException(null, "等待语音转写结果超时（已轮询 " + maxPollAttempts + " 次）");
    }

    private String getResult(String taskId) {
        ApiResponse response = postForm("/getResult", taskParams(taskId));
        String data = response.data();
        if (data == null || data.isBlank()) {
            return "";
        }
        Sentence[] sentences;
        try {
            sentences = objectMapper.readValue(data, Sentence[].class);
        } catch (RuntimeException ex) {
            throw new LfasrException(null, "解析语音转写结果失败");
        }
        StringJoiner joiner = new StringJoiner("\n");
        for (Sentence sentence : sentences) {
            if (sentence != null && sentence.onebest() != null && !sentence.onebest().isBlank()) {
                joiner.add(sentence.onebest());
            }
        }
        return joiner.toString();
    }

    private Progress parseProgress(String data) {
        if (data == null || data.isBlank()) {
            throw new LfasrException(null, "语音转写进度返回为空");
        }
        try {
            return objectMapper.readValue(data, Progress.class);
        } catch (RuntimeException ex) {
            throw new LfasrException(null, "解析语音转写进度失败");
        }
    }

    private ApiResponse postForm(String path, Map<String, String> params) {
        ApiResponse response = transport.postForm(path, params);
        ensureSuccess(response, path);
        return response;
    }

    private static void ensureSuccess(ApiResponse response, String action) {
        if (response == null) {
            throw new LfasrException(null, "语音转写接口未返回结果：" + action);
        }
        if (!response.succeeded()) {
            String message = response.failed() == null || response.failed().isBlank()
                    ? "语音转写接口返回失败：" + action
                    : response.failed();
            throw new LfasrException(response.errNo(), message);
        }
    }

    private Map<String, String> authParams() {
        long ts = clock.instant().getEpochSecond();
        Map<String, String> params = new LinkedHashMap<>();
        params.put("app_id", appId);
        params.put("ts", String.valueOf(ts));
        params.put("signa", sign(appId, secretKey, ts));
        return params;
    }

    private Map<String, String> taskParams(String taskId) {
        Map<String, String> params = authParams();
        params.put("task_id", taskId);
        return params;
    }

    static String sign(String appId, String secretKey, long ts) {
        try {
            MessageDigest md5 = MessageDigest.getInstance("MD5");
            byte[] digest = md5.digest((appId + ts).getBytes(StandardCharsets.UTF_8));
            String md5Hex = HexFormat.of().formatHex(digest);
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            return Base64.getEncoder().encodeToString(mac.doFinal(md5Hex.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("生成讯飞语音转写签名失败", ex);
        }
    }

    private List<byte[]> slice(byte[] audio) {
        List<byte[]> slices = new ArrayList<>();
        for (int offset = 0; offset < audio.length; offset += sliceSizeBytes) {
            int end = Math.min(audio.length, offset + sliceSizeBytes);
            slices.add(Arrays.copyOfRange(audio, offset, end));
        }
        return slices;
    }

    private static void sleep(Duration interval) {
        if (interval == null || interval.isZero() || interval.isNegative()) {
            return;
        }
        try {
            Thread.sleep(interval.toMillis());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new LfasrException(null, "等待语音转写结果被中断");
        }
    }

    /** 与讯飞官方 demo 一致：首个切片 ID 为 aaaaaaaaaa，其后按末位递增。 */
    static final class SliceIdGenerator {

        private static final String INITIAL = "aaaaaaaaa`";

        private final char[] chars;

        SliceIdGenerator() {
            this.chars = INITIAL.toCharArray();
        }

        String getNextSliceId() {
            for (int i = chars.length - 1; i >= 0; i--) {
                if (chars[i] < 'z') {
                    chars[i]++;
                    break;
                }
                chars[i] = 'a';
            }
            return new String(chars);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ApiResponse(
            Integer ok,
            @JsonProperty("err_no") Integer errNo,
            String failed,
            String data) {

        boolean succeeded() {
            return ok != null && ok == 0 && errNo != null && errNo == 0;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Progress(String desc, int status) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Sentence(String bg, String ed, String onebest, String speaker) {
    }
}
