package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotBlank;

/** 甲01：教师交接请求；交接后旧授课人、旧审核人保持原值，仅转移当前职责与待批事项。 */
public record TeacherHandoverRequest(
        @NotBlank(message = "不能为空") String successorTeacherId,
        String reason) {
}
