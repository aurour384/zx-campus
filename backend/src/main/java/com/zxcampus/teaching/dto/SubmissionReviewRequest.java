package com.zxcampus.teaching.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 乙04：通过或退回某一提交版本。
 * 退回必须写清问题与需补齐材料；通过时的 comment 作为评语。
 */
public record SubmissionReviewRequest(
        @NotBlank(message = "decision 不能为空") String decision,
        @NotBlank(message = "审核意见不能为空") @Size(max = 2000) String comment,
        @Size(max = 2000) String requiredFix) {
}
