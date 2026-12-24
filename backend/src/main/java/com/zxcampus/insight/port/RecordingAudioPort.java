package com.zxcampus.insight.port;

import java.util.Optional;

/**
 * 按录屏引用读取录屏音频的端口。录屏文件存储与回看由平台模块（丁）负责，
 * 丙06 只按 recordingId 读取音频内容；平台文件接口就绪前没有真实实现，
 * 调用方需处理读取不到音频的情况。
 */
public interface RecordingAudioPort {

    Optional<RecordingAudio> findAudio(String recordingId);
}
