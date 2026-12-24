package com.zxcampus.platform.support;

import com.zxcampus.common.api.ApiException;

public final class PlatformIds {

    private PlatformIds() {
    }

    public static Long parse(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 不能为空");
        }
        try {
            long id = Long.parseLong(value.trim());
            if (id <= 0) {
                throw new NumberFormatException("non-positive");
            }
            return id;
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 必须为正整数");
        }
    }
}
