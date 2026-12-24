package com.zxcampus.teaching.support;

import com.zxcampus.common.api.ApiException;

public final class TeachingIds {

    private TeachingIds() {
    }

    public static Long parse(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 不能为空");
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 必须为数字编号");
        }
    }

    public static Long parseOptional(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return parse(value, fieldName);
    }

    public static String str(Long value) {
        return value == null ? null : String.valueOf(value);
    }

    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
