package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class SampleAiCapabilityInvokerTest {

    private final SampleAiCapabilityInvoker invoker = new SampleAiCapabilityInvoker();
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void courseOutlineDraftReturnsStructuredSimulatedItems() {
        AiCapabilityResult result = invoker.invoke(new AiCapabilityRequest(
                "WORKFLOW_RUN", "DRAFT-1", "COURSE_OUTLINE_DRAFT", "v1", "v1",
                "{\"versionCode\":\"DRAFT-1\",\"name\":\"AI 草案联调样例\",\"topicHints\":[\"登录鉴权\",\"排课冲突\"]}"));

        assertThat(result.success()).isTrue();
        assertThat(result.simulated()).isTrue();
        JsonNode root = mapper.readTree(result.output());
        assertThat(root.get("simulated").asBoolean()).isTrue();
        assertThat(root.get("note").asString()).contains("模拟");
        JsonNode items = root.get("items");
        assertThat(items.size()).isEqualTo(7);
        assertThat(items.get(0).get("level").asString()).isEqualTo("STAGE");
        assertThat(items.get(0).get("name").asString()).isEqualTo("阶段一");
        assertThat(items.get(0).get("parentIndex").isNull()).isTrue();
        assertThat(items.get(0).get("sortOrder").asInt()).isEqualTo(1);
        // 第一个 topic 链：TOPIC(1) → CHAPTER(2) → LESSON(3)，parentIndex 指向报名在 items 中的下标
        assertThat(items.get(1).get("level").asString()).isEqualTo("TOPIC");
        assertThat(items.get(1).get("name").asString()).isEqualTo("登录鉴权");
        assertThat(items.get(1).get("parentIndex").asInt()).isEqualTo(0);
        assertThat(items.get(2).get("level").asString()).isEqualTo("CHAPTER");
        assertThat(items.get(2).get("parentIndex").asInt()).isEqualTo(1);
        assertThat(items.get(3).get("level").asString()).isEqualTo("LESSON");
        assertThat(items.get(3).get("parentIndex").asInt()).isEqualTo(2);
        // 第二个 topic 链：TOPIC(4) → CHAPTER(5) → LESSON(6)
        assertThat(items.get(4).get("level").asString()).isEqualTo("TOPIC");
        assertThat(items.get(4).get("name").asString()).isEqualTo("排课冲突");
        assertThat(items.get(4).get("parentIndex").asInt()).isEqualTo(0);
        assertThat(items.get(6).get("parentIndex").asInt()).isEqualTo(5);
        for (int i = 0; i < items.size(); i++) {
            assertThat(items.get(i).get("sortOrder").asInt()).isEqualTo(i + 1);
        }
    }

    @Test
    void courseOutlineDraftFallsBackToDefaultTopicWithoutHints() {
        AiCapabilityResult result = invoker.invoke(new AiCapabilityRequest(
                "WORKFLOW_RUN", "DRAFT-2", "COURSE_OUTLINE_DRAFT", "v1", null, null));

        assertThat(result.success()).isTrue();
        JsonNode root = mapper.readTree(result.output());
        JsonNode items = root.get("items");
        assertThat(items.size()).isEqualTo(4);
        assertThat(items.get(1).get("level").asString()).isEqualTo("TOPIC");
        assertThat(items.get(1).get("name").asString()).isEqualTo("示例主题");
        assertThat(items.get(3).get("level").asString()).isEqualTo("LESSON");
        assertThat(items.get(3).get("parentIndex").asInt()).isEqualTo(2);
    }

    @Test
    void courseOutlineDraftFailVersionKeepsRetrySemantics() {
        AiCapabilityRequest request = new AiCapabilityRequest(
                "WORKFLOW_RUN", "DRAFT-FAIL-1", "COURSE_OUTLINE_DRAFT", "v1-fail", "v1",
                "{\"topicHints\":[\"幂等\"]}");

        AiCapabilityResult first = invoker.invoke(request);
        AiCapabilityResult second = invoker.invoke(request);

        assertThat(first.success()).isFalse();
        assertThat(first.simulated()).isTrue();
        assertThat(first.errorCode()).isEqualTo("SAMPLE_CAPABILITY_FAILURE");
        assertThat(second.success()).isTrue();
        assertThat(mapper.readTree(second.output()).get("items").size()).isEqualTo(4);
    }

    @Test
    void otherCapabilitiesKeepTextSampleOutput() {
        AiCapabilityResult result = invoker.invoke(new AiCapabilityRequest(
                "LESSON_PLAN", "biz-1", "LESSON_PLAN_REVIEW", "v1", "v1", "教案内容"));

        assertThat(result.success()).isTrue();
        assertThat(result.simulated()).isTrue();
        assertThat(result.output()).contains("模拟").contains("LESSON_PLAN_REVIEW@v1");
    }
}
