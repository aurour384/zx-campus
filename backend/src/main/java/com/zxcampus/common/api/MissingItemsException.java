package com.zxcampus.common.api;

import java.util.List;

/**
 * 必交项缺失：返回缺项编码清单，前端据此保留已填内容并逐项提示。
 */
public class MissingItemsException extends RuntimeException {

    private final List<String> missingItemCodes;

    public MissingItemsException(List<String> missingItemCodes) {
        super("缺少必交项：" + String.join("、", missingItemCodes));
        this.missingItemCodes = List.copyOf(missingItemCodes);
    }

    public List<String> getMissingItemCodes() {
        return missingItemCodes;
    }
}
