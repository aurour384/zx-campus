package com.zxcampus.insight.adapter;

import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 样例能力适配器（模拟，不是真实模型或转写服务）。
 * 结果统一标注 simulated=true，输出文本带「模拟」字样；真实服务接入后替换本适配器。
 * 能力版本号包含 "fail" 时：同一业务对象的首次调用返回失败，重试返回成功，用于演示失败原因留存与重试。
 */
@Component
public class SampleAiCapabilityInvoker implements AiCapabilityPort {

    static final String COURSE_OUTLINE_DRAFT = "COURSE_OUTLINE_DRAFT";
    private static final Pattern TOPIC_HINTS = Pattern.compile("\"topicHints\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL);
    private static final Pattern QUOTED = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final List<String> DEFAULT_TOPICS = List.of("示例主题");

    private final Map<String, AtomicInteger> attemptsByTarget = new ConcurrentHashMap<>();

    @Override
    public boolean simulated() {
        return true;
    }

    @Override
    public AiCapabilityResult invoke(AiCapabilityRequest request) {
        String targetKey = request.bizType() + "|" + request.bizId() + "|" + request.capabilityCode();
        if (failsOnFirstAttempt(request.capabilityVersion())
                && attemptsByTarget.computeIfAbsent(targetKey, key -> new AtomicInteger()).incrementAndGet() == 1) {
            return AiCapabilityResult.failed(true, "SAMPLE_CAPABILITY_FAILURE",
                    "模拟：能力服务暂时不可用，请稍后重试");
        }
        if (COURSE_OUTLINE_DRAFT.equals(request.capabilityCode())) {
            return AiCapabilityResult.succeeded(true, courseDraftSample(request));
        }
        StringBuilder output = new StringBuilder("模拟结果：能力 ")
                .append(request.capabilityCode()).append("@").append(request.capabilityVersion())
                .append(" 已处理 ").append(request.bizType()).append("/").append(request.bizId());
        if (StringUtils.hasText(request.inputVersion())) {
            output.append("（资料版本 ").append(request.inputVersion()).append("）");
        }
        output.append("。未接入真实服务，结果仅供演示。");
        return AiCapabilityResult.succeeded(true, output.toString());
    }

    /** COURSE_OUTLINE_DRAFT（甲07 课程草案）模拟输出：与真实模型约定一致的 {"items":[...]} 结构，并标注 simulated/模拟。 */
    private static String courseDraftSample(AiCapabilityRequest request) {
        List<String> topics = topicHints(request.inputPayload());
        StringBuilder items = new StringBuilder();
        items.append("{\"level\":\"STAGE\",\"name\":\"阶段一\",\"parentIndex\":null,\"sortOrder\":1}");
        int index = 1;
        int sort = 2;
        for (String topic : topics) {
            int topicIndex = index;
            items.append(",{\"level\":\"TOPIC\",\"name\":\"").append(escapeJson(topic))
                    .append("\",\"parentIndex\":0,\"sortOrder\":").append(sort++).append('}');
            int chapterIndex = index + 1;
            items.append(",{\"level\":\"CHAPTER\",\"name\":\"").append(escapeJson(topic + "·基础章节"))
                    .append("\",\"parentIndex\":").append(topicIndex).append(",\"sortOrder\":").append(sort++).append('}');
            items.append(",{\"level\":\"LESSON\",\"name\":\"").append(escapeJson(topic + "·课题草案"))
                    .append("\",\"parentIndex\":").append(chapterIndex).append(",\"sortOrder\":").append(sort++).append('}');
            index += 3;
        }
        String note = "模拟：能力 " + request.capabilityCode() + "@" + request.capabilityVersion()
                + " 已处理 " + request.bizType() + "/" + request.bizId()
                + (StringUtils.hasText(request.inputVersion()) ? "（资料版本 " + request.inputVersion() + "）" : "")
                + "。未接入真实服务，结果仅供演示。";
        return "{\"simulated\":true,\"note\":\"" + escapeJson(note) + "\",\"items\":[" + items + "]}";
    }

    private static List<String> topicHints(String inputPayload) {
        if (!StringUtils.hasText(inputPayload)) {
            return DEFAULT_TOPICS;
        }
        Matcher block = TOPIC_HINTS.matcher(inputPayload);
        if (!block.find()) {
            return DEFAULT_TOPICS;
        }
        Set<String> hints = new LinkedHashSet<>();
        Matcher quoted = QUOTED.matcher(block.group(1));
        while (quoted.find()) {
            String value = quoted.group(1).trim();
            if (!value.isEmpty()) {
                hints.add(value);
            }
        }
        return hints.isEmpty() ? DEFAULT_TOPICS : new ArrayList<>(hints);
    }

    private static String escapeJson(String value) {
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        out.append(String.format("\\u%04x", (int) ch));
                    } else {
                        out.append(ch);
                    }
                }
            }
        }
        return out.toString();
    }

    private static boolean failsOnFirstAttempt(String capabilityVersion) {
        return capabilityVersion != null && capabilityVersion.toLowerCase(Locale.ROOT).contains("fail");
    }
}
