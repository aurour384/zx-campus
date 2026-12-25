package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/** 甲07：人工核对草案课题后入稿，仅允许核对 DRAFT 版本内的课题。 */
public record DraftReviewRequest(@NotEmpty(message = "不能为空") List<String> itemIds) {
}
