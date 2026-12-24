package com.zxcampus.insight.port;

/**
 * 录屏音频文件内容。fileName 为讯飞语音转写接口要求的文件名（含后缀，如 classroom.mp4 音频提取后的 mp3）。
 */
public record RecordingAudio(String fileName, byte[] content) {
}
