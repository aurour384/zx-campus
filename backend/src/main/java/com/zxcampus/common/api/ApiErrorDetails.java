package com.zxcampus.common.api;

import java.util.List;

public record ApiErrorDetails(String code, String message, String traceId, List<String> missingItemCodes) {
}
