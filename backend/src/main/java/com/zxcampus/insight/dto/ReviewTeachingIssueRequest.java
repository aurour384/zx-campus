package com.zxcampus.insight.dto;

import jakarta.validation.constraints.NotBlank;

public record ReviewTeachingIssueRequest(
        @NotBlank(message = "不能为空") String operator,
        @NotBlank(message = "不能为空") String decision,
        String note) {
}
