package com.zxcampus.insight.adapter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class FakeLfasrTransport implements LfasrTransport {

    final List<String> paths = new ArrayList<>();
    final List<Map<String, String>> queries = new ArrayList<>();
    final List<byte[]> uploads = new ArrayList<>();
    final Deque<LfasrClient.ApiResponse> resultResponses = new ArrayDeque<>();

    LfasrClient.ApiResponse uploadResponse = new LfasrClient.ApiResponse(
            "000000", "success", new LfasrClient.Content("order-01", 10, null, null));
    LfasrClient.ApiResponse resultResponse = FakeLfasrTransport.result(4, null, "{\"lattice\":[]}");

    static LfasrClient.ApiResponse ok(LfasrClient.Content content) {
        return new LfasrClient.ApiResponse("000000", "success", content);
    }

    static LfasrClient.ApiResponse fail(String code, String descInfo) {
        return new LfasrClient.ApiResponse(code, descInfo, null);
    }

    static LfasrClient.ApiResponse result(int status, Integer failType, String orderResult) {
        return ok(new LfasrClient.Content(null, null, new LfasrClient.OrderInfo(status, failType), orderResult));
    }

    @Override
    public LfasrClient.ApiResponse upload(String path, Map<String, String> queryParams, byte[] content) {
        record(path, queryParams);
        uploads.add(content);
        return uploadResponse;
    }

    @Override
    public LfasrClient.ApiResponse getResult(String path, Map<String, String> queryParams) {
        record(path, queryParams);
        if (resultResponses.isEmpty()) {
            return resultResponse;
        }
        return resultResponses.size() > 1 ? resultResponses.poll() : resultResponses.peek();
    }

    long count(String path) {
        return paths.stream().filter(path::equals).count();
    }

    private void record(String path, Map<String, String> queryParams) {
        paths.add(path);
        queries.add(new LinkedHashMap<>(queryParams));
    }
}
