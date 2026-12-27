package com.zxcampus.insight.adapter;

import com.zxcampus.insight.port.AiCapabilityPort;
import com.zxcampus.insight.port.AiCapabilityRequest;
import com.zxcampus.insight.port.AiCapabilityResult;
import com.zxcampus.insight.port.RecordingAudio;
import com.zxcampus.insight.port.RecordingAudioPort;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/**
 * 真实转写适配器：把丙06 的 SCREENING_TRANSCRIBE 接到讯飞语音转写（LFASR），
 * 其余能力（如录制后评价）仍委托给样例适配器。
 * 仅当 zx.insight.lfasr.enabled=true 时生效，结果标注 simulated=false；
 * 未启用时仍由 {@link SampleAiCapabilityInvoker} 提供全部模拟结果。
 * 由 {@link InsightCapabilityRouter} 按 supports 路由到本适配器。
 */
@Component
@ConditionalOnExpression("'${zx.insight.lfasr.enabled:true}' == 'true' and '${zx.insight.lfasr.app-id:}' != '' and '${zx.insight.lfasr.secret-key:}' != ''")
public class IFlytekLfasrTranscriptionInvoker implements AiCapabilityPort {

    static final String TRANSCRIBE_CAPABILITY = "SCREENING_TRANSCRIBE";

    private final SampleAiCapabilityInvoker sampleInvoker;
    private final LfasrClient lfasrClient;
    private final RecordingAudioPort audioPort;

    @Autowired
    public IFlytekLfasrTranscriptionInvoker(
            SampleAiCapabilityInvoker sampleInvoker, LfasrClient lfasrClient,
            ObjectProvider<RecordingAudioPort> audioPortProvider) {
        this(sampleInvoker, lfasrClient,
                audioPortProvider.getIfAvailable(() -> recordingId -> Optional.empty()));
    }

    IFlytekLfasrTranscriptionInvoker(
            SampleAiCapabilityInvoker sampleInvoker, LfasrClient lfasrClient, RecordingAudioPort audioPort) {
        this.sampleInvoker = sampleInvoker;
        this.lfasrClient = lfasrClient;
        this.audioPort = audioPort;
    }

    @Override
    public boolean simulated() {
        return false;
    }

    @Override
    public boolean supports(String capabilityCode) {
        return TRANSCRIBE_CAPABILITY.equals(capabilityCode);
    }

    @Override
    public AiCapabilityResult invoke(AiCapabilityRequest request) {
        if (!TRANSCRIBE_CAPABILITY.equals(request.capabilityCode())) {
            return sampleInvoker.invoke(request);
        }
        Optional<RecordingAudio> audio = audioPort.findAudio(request.bizId());
        if (audio.isEmpty() || audio.get().content() == null || audio.get().content().length == 0) {
            return AiCapabilityResult.failed(false, "LFASR_AUDIO_UNAVAILABLE",
                    "未获取到录屏音频文件（录屏文件读取接口待平台模块提供）");
        }
        try {
            String transcript = lfasrClient.transcribe(audio.get().fileName(), audio.get().content());
            return AiCapabilityResult.succeeded(false, transcript);
        } catch (LfasrException ex) {
            String code = ex.errNo() == null ? "LFASR_ERROR" : "LFASR_" + ex.errNo();
            return AiCapabilityResult.failed(false, code, ex.getMessage());
        } catch (RuntimeException ex) {
            String detail = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            return AiCapabilityResult.failed(false, "LFASR_ERROR", "调用讯飞语音转写异常：" + detail);
        }
    }
}
