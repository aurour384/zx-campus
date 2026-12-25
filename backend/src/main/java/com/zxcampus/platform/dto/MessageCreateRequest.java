package com.zxcampus.platform.dto;

import jakarta.validation.constraints.NotBlank;

public record MessageCreateRequest(
        @NotBlank(message = "recipientAccountId 不能为空") String recipientAccountId,
        @NotBlank(message = "eventKey 不能为空") String eventKey,
        @NotBlank(message = "标题不能为空") String title,
        String content,
        String sourceType,
        String sourceId,
        String actionPath) {
}
