package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

/** 甲07：请求生成课程草案；草案课题未经人工核对（ai_reviewed=0），不得进入正式稿。 */
public record CourseDraftRequest(
        @NotBlank(message = "不能为空") String versionCode,
        @NotBlank(message = "不能为空") String name,
        @NotBlank(message = "不能为空") String initiatorId,
        String inputVersion,
        List<String> topicHints) {
}
