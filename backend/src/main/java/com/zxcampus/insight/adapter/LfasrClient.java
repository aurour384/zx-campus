package com.zxcampus.insight.adapter;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 讯飞「录音文件转写（标准版）LFASR v2」REST 客户端：
 * POST /upload（上传音频，返回 orderId）→ POST /getResult 轮询（status 3 处理中 / 4 完成 / -1 失败）。
 * 签名：Base64(HmacSHA1(MD5(appId + ts), secretKey))，ts 为秒级时间戳。
 * 仅在 zx.insight.lfasr.enabled=true 时通过配置装配，默认不启用、不发起真实调用。
 */
public class LfasrClient {

    static final int STATUS_COMPLETED = 4;
    static final int STATUS_FAILED = -1;
    static final int DEFAULT_DURATION_SECONDS = 60;
    static final String RESULT_TYPE = "transfer";

    private final String appId;
    private final String secretKey;
    private final LfasrTransport transport;
    private final Duration pollInterval;
    private final int maxPollAttempts;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    LfasrClient(String appId, String secretKey, LfasrTransport transport,
                Duration pollInterval, int maxPollAttempts) {
        this(appId, secretKey, transport, pollInterval, maxPollAttempts,
                new ObjectMapper(), Clock.systemUTC());
    }

    LfasrClient(String appId, String secretKey, LfasrTransport transport,
                Duration pollInterval, int maxPollAttempts,
                ObjectMapper objectMapper, Clock clock) {
        this.appId = appId;
        this.secretKey = secretKey;
        this.transport = transport;
        this.pollInterval = pollInterval;
        this.maxPollAttempts = maxPollAttempts;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public String transcribe(String fileName, byte[] audio) {
        if (audio == null || audio.length == 0) {
            throw new IllegalArgumentException("录屏音频内容不能为空");
        }
        String effectiveName = fileName == null || fileName.isBlank() ? "recording.mp3" : fileName.trim();
        String orderId = upload(effectiveName, audio);
        String orderResult = awaitResult(orderId);
        return parseTranscript(orderResult);
    }

    private String upload(String fileName, byte[] audio) {
        Map<String, String> params = authParams();
        params.put("fileName", fileName);
        params.put("fileSize", String.valueOf(audio.length));
        params.put("duration", String.valueOf(estimateDurationSeconds(audio)));
        params.put("audioMode", "fileStream");
        ApiResponse response = transport.upload("/upload", params, audio);
        ensureSuccess(response, "上传音频");
        Content content = response.content();
        String orderId = content == null ? null : content.orderId();
        if (orderId == null || orderId.isBlank()) {
            throw new LfasrException(null, "语音转写上传未返回任务 orderId");
        }
        return orderId;
    }

    private String awaitResult(String orderId) {
        for (int attempt = 1; attempt <= maxPollAttempts; attempt++) {
            Map<String, String> params = authParams();
            params.put("orderId", orderId);
            params.put("resultType", RESULT_TYPE);
            ApiResponse response = transport.getResult("/getResult", params);
            ensureSuccess(response, "查询转写结果");
            Content content = response.content();
            OrderInfo info = content == null ? null : content.orderInfo();
            Integer status = info == null ? null : info.status();
            if (status != null && status == STATUS_COMPLETED) {
                return content.orderResult();
            }
            if (status != null && status == STATUS_FAILED) {
                String failType = info.failType() == null ? "未知" : String.valueOf(info.failType());
                throw new LfasrException(null, "语音转写任务失败（failType=" + failType + "）");
            }
            if (attempt < maxPollAttempts) {
                sleep(pollInterval);
            }
        }
        throw new LfasrException(null, "等待语音转写结果超时（已轮询 " + maxPollAttempts + " 次）");
    }

    private String parseTranscript(String orderResult) {
        if (orderResult == null || orderResult.isBlank()) {
            return "";
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(orderResult);
        } catch (RuntimeException ex) {
            throw new LfasrException(null, "解析语音转写结果失败");
        }
        JsonNode lattice = root == null ? null : root.get("lattice");
        if (lattice == null || !lattice.isArray()) {
            return "";
        }
        StringJoiner joiner = new StringJoiner("\n");
        for (JsonNode item : lattice.values()) {
            String line = extractLine(item);
            if (line != null && !line.isBlank()) {
                joiner.add(line);
            }
        }
        return joiner.toString();
    }

    private String extractLine(JsonNode item) {
        if (item == null) {
            return null;
        }
        JsonNode best = item.get("json_1best");
        if (best == null) {
            return null;
        }
        if (best.isString()) {
            try {
                best = objectMapper.readTree(best.asString());
            } catch (RuntimeException ex) {
                return null;
            }
        }
        if (best == null || !best.isObject()) {
            return null;
        }
        JsonNode rt = best.path("st").path("rt");
        if (!rt.isArray()) {
            return null;
        }
        StringBuilder line = new StringBuilder();
        for (JsonNode rtNode : rt.values()) {
            for (JsonNode ws : rtNode.path("ws").values()) {
                for (JsonNode cw : ws.path("cw").values()) {
                    JsonNode word = cw.get("w");
                    if (word != null && word.isString()) {
                        line.append(word.asString());
                    }
                }
            }
        }
        return line.toString().trim();
    }

    private static void ensureSuccess(ApiResponse response, String action) {
        if (response == null) {
            throw new LfasrException(null, "语音转写接口未返回结果：" + action);
        }
        if (response.succeeded()) {
            return;
        }
        String desc = response.descInfo();
        if (desc == null || desc.isBlank()) {
            desc = response.code() == null
                    ? "语音转写接口返回失败：" + action
                    : "语音转写接口返回失败：" + action + "（code=" + response.code() + "）";
        }
        throw new LfasrException(parseErrorNo(response.code()), desc);
    }

    private static Integer parseErrorNo(String code) {
        if (code == null || code.isBlank() || "000000".equals(code)) {
            return null;
        }
        try {
            return Integer.valueOf(code.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Map<String, String> authParams() {
        long ts = clock.instant().getEpochSecond();
        Map<String, String> params = new LinkedHashMap<>();
        params.put("appId", appId);
        params.put("ts", String.valueOf(ts));
        params.put("signa", sign(appId, secretKey, ts));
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

    /** WAV 按 fmt 的 byteRate 与 data 大小估算时长（秒）；非 WAV 或无法解析时按默认 60 秒。 */
    static int estimateDurationSeconds(byte[] audio) {
        if (audio == null || audio.length < 44) {
            return DEFAULT_DURATION_SECONDS;
        }
        if (!matches(audio, 0, "RIFF") || !matches(audio, 8, "WAVE")) {
            return DEFAULT_DURATION_SECONDS;
        }
        int byteRate = 0;
        int dataSize = -1;
        int pos = 12;
        while (pos + 8 <= audio.length) {
            String chunkId = new String(audio, pos, 4, StandardCharsets.US_ASCII);
            int size = littleEndianInt(audio, pos + 4);
            if (size < 0) {
                break;
            }
            if ("fmt ".equals(chunkId) && pos + 8 + 16 <= audio.length) {
                byteRate = littleEndianInt(audio, pos + 8 + 8);
            } else if ("data".equals(chunkId)) {
                dataSize = Math.min(size, audio.length - (pos + 8));
                break;
            }
            pos += 8 + size + (size & 1);
        }
        if (byteRate <= 0 || dataSize <= 0) {
            return DEFAULT_DURATION_SECONDS;
        }
        return Math.max(1, (int) Math.round(dataSize / (double) byteRate));
    }

    private static boolean matches(byte[] audio, int offset, String text) {
        if (offset + text.length() > audio.length) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if ((char) audio[offset + i] != text.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static int littleEndianInt(byte[] audio, int offset) {
        if (offset + 4 > audio.length) {
            return -1;
        }
        return (audio[offset] & 0xFF)
                | ((audio[offset + 1] & 0xFF) << 8)
                | ((audio[offset + 2] & 0xFF) << 16)
                | ((audio[offset + 3] & 0xFF) << 24);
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

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ApiResponse(String code, String descInfo, Content content) {

        boolean succeeded() {
            return "000000".equals(code);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Content(String orderId, Integer taskEstimateTime, OrderInfo orderInfo, String orderResult) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OrderInfo(Integer status, Integer failType) {
    }
}
