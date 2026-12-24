package com.zxcampus.insight.adapter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class FakeLfasrTransport implements LfasrTransport {

    final List<String> paths = new ArrayList<>();
    final List<Map<String, String>> forms = new ArrayList<>();
    final List<String> fileNames = new ArrayList<>();
    final List<byte[]> uploadedSlices = new ArrayList<>();
    final Deque<LfasrClient.ApiResponse> progressResponses = new ArrayDeque<>();

    LfasrClient.ApiResponse prepareResponse = ok("task-01");
    LfasrClient.ApiResponse mergeResponse = ok("{\"desc\":\"任务创建成功\",\"status\":0}");
    LfasrClient.ApiResponse resultResponse = ok("[{\"onebest\":\"第一句。\"}]");

    static LfasrClient.ApiResponse ok(String data) {
        return new LfasrClient.ApiResponse(0, 0, null, data);
    }

    static LfasrClient.ApiResponse fail(int errNo, String failed) {
        return new LfasrClient.ApiResponse(-1, errNo, failed, null);
    }

    @Override
    public LfasrClient.ApiResponse postForm(String path, Map<String, String> params) {
        record(path, params);
        return switch (path) {
            case "/prepare" -> prepareResponse;
            case "/merge" -> mergeResponse;
            case "/getProgress" -> progressResponses.size() > 1
                    ? progressResponses.poll()
                    : progressResponses.peek();
            case "/getResult" -> resultResponse;
            default -> throw new IllegalStateException("未预期的讯飞接口路径：" + path);
        };
    }

    @Override
    public LfasrClient.ApiResponse postMultipart(
            String path, Map<String, String> params, String fileName, byte[] content) {
        record(path, params);
        fileNames.add(fileName);
        uploadedSlices.add(content);
        return ok(null);
    }

    List<String> sliceIds() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < paths.size(); i++) {
            if ("/upload".equals(paths.get(i))) {
                ids.add(forms.get(i).get("slice_id"));
            }
        }
        return ids;
    }

    long count(String path) {
        return paths.stream().filter(path::equals).count();
    }

    private void record(String path, Map<String, String> params) {
        paths.add(path);
        forms.add(new LinkedHashMap<>(params));
    }
}
