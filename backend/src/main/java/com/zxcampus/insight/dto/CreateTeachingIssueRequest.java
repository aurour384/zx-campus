package com.zxcampus.insight.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateTeachingIssueRequest(
        @NotBlank(message = "不能为空") String scopeType,
        @NotBlank(message = "不能为空") String scopeRef,
        @NotBlank(message = "不能为空") String title,
        String description,
        @NotBlank(message = "不能为空") String recordType,
        @NotBlank(message = "不能为空") String recordRef,
        @NotBlank(message = "不能为空") String teacherId,
        @NotBlank(message = "不能为空") String requirement,
        @NotBlank(message = "不能为空") String operator) {
}
