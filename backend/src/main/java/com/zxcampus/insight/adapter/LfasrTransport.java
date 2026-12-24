package com.zxcampus.insight.adapter;

import java.util.Map;

/**
 * 讯飞语音转写 REST 请求的传输层抽象，便于单元测试替换真实 HTTP 调用。
 */
interface LfasrTransport {

    LfasrClient.ApiResponse postForm(String path, Map<String, String> params);

    LfasrClient.ApiResponse postMultipart(String path, Map<String, String> params, String fileName, byte[] content);
}
