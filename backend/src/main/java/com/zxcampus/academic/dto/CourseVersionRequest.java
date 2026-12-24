package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CourseVersionRequest(
        @NotBlank(message = "课程版本编码不能为空") @Size(max = 64) String versionCode,
        @NotBlank(message = "课程版本名称不能为空") @Size(max = 128) String name) {
}
