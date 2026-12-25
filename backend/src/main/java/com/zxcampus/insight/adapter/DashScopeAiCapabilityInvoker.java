package com.zxcampus.insight.adapter;

import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 真实模型适配器：把丙03–丙07 的文本类 AI 能力接到通义千问（DashScope OpenAI 兼容接口）。
 * 语音转写 SCREENING_TRANSCRIBE 不接管，仍由讯飞 LFASR 或样例适配器处理。
 * 仅当 zx.insight.dashscope.enabled=true 时生效，结果标注 simulated=false；
 * 未启用时仍由 {@link SampleAiCapabilityInvoker} 提供全部模拟结果。
 * 由 {@link InsightCapabilityRouter} 按 supports 路由到本适配器。
 */
@Component
@ConditionalOnProperty(prefix = "zx.insight.dashscope", name = "enabled", havingValue = "true")
public class DashScopeAiCapabilityInvoker implements AiCapabilityPort {

    static final String TRANSCRIBE_CAPABILITY = "SCREENING_TRANSCRIBE";

    static final String SYSTEM_PROMPT = "你是「知行课堂」的教学辅助 AI。只依据用户提供的材料与输入作答，"
            + "不得虚构经历或引用未提供的材料；不引用同学作品或整班录屏；回答使用中文，条理清晰、简洁。";

    private static final Map<String, String> INSTRUCTIONS = Map.of(
            "LEARNING_QA", "回答学生的学习问题，尽量指明依据来自哪份选定材料；材料中没有依据时明确说明材料不足，不要编造。",
            "MOCK_INTERVIEW", "根据岗位要求与选定材料生成面试问题及参考回答要点，不得虚构候选人经历。",
            "RESUME_ASSIST", "仅基于选定材料给出简历修改建议，不得虚构经历或夸大事实。",
            "JOB_MATCH", "对照岗位要求与选定材料，列出匹配点、差距与准备建议，不得虚构经历。",
            "RECORDING_EVALUATION", "根据课堂录屏转写文本评价教学，给出教学目标达成、环节安排与改进建议，不要虚构转写中没有的内容。");

    private final SampleAiCapabilityInvoker sampleInvoker;
    private final DashScopeClient dashScopeClient;

    public DashScopeAiCapabilityInvoker(
            SampleAiCapabilityInvoker sampleInvoker, DashScopeClient dashScopeClient) {
        this.sampleInvoker = sampleInvoker;
        this.dashScopeClient = dashScopeClient;
    }

    @Override
    public boolean simulated() {
        return false;
    }

    @Override
    public boolean supports(String capabilityCode) {
        return StringUtils.hasText(capabilityCode) && !TRANSCRIBE_CAPABILITY.equals(capabilityCode);
    }

    @Override
    public AiCapabilityResult invoke(AiCapabilityRequest request) {
        if (!supports(request.capabilityCode())) {
            return sampleInvoker.invoke(request);
        }
        try {
            String output = dashScopeClient.chat(SYSTEM_PROMPT, buildPrompt(request));
            return AiCapabilityResult.succeeded(false, output);
        } catch (DashScopeException ex) {
            return AiCapabilityResult.failed(false, ex.code(), ex.getMessage());
        } catch (RuntimeException ex) {
            String detail = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            return AiCapabilityResult.failed(false, "DASHSCOPE_ERROR", "调用通义千问异常：" + detail);
        }
    }

    static String buildPrompt(AiCapabilityRequest request) {
        String instruction = INSTRUCTIONS.getOrDefault(
                request.capabilityCode(), "根据任务说明与输入内容完成该能力的处理，只依据给定材料，不虚构事实。");
        StringBuilder prompt = new StringBuilder();
        prompt.append("任务要求：").append(instruction).append('\n');
        prompt.append("能力编号：").append(request.capabilityCode())
                .append('@').append(request.capabilityVersion()).append('\n');
        prompt.append("业务对象：").append(request.bizType()).append('/').append(request.bizId()).append('\n');
        if (StringUtils.hasText(request.inputVersion())) {
            prompt.append("资料版本：").append(request.inputVersion()).append('\n');
        }
        if (StringUtils.hasText(request.inputPayload())) {
            prompt.append("输入内容：\n").append(request.inputPayload());
        }
        return prompt.toString();
    }
}
