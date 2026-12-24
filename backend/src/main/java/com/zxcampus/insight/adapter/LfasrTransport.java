package com.zxcampus.insight.adapter;

import java.util.Map;

/**
 * 讯飞语音转写（LFASR v2）REST 请求的传输层抽象，便于单元测试替换真实 HTTP 调用。
 */
interface LfasrTransport {

    LfasrClient.ApiResponse upload(String path, Map<String, String> queryParams, byte[] content);

    LfasrClient.ApiResponse getResult(String path, Map<String, String> queryParams);
}
