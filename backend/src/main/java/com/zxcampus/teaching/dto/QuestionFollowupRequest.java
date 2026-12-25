package com.zxcampus.teaching.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 乙06：负责老师记录跟进意见；追加记录，不覆盖原疑问。 */
public record QuestionFollowupRequest(
        @NotBlank(message = "跟进意见不能为空") @Size(max = 2000) String content) {
}
