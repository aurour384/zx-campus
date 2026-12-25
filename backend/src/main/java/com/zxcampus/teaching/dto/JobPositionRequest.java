package com.zxcampus.teaching.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 乙07 · A13：管理者维护平台招聘岗位的来源、职责和技能要求；status 为空时保持或默认 ENABLED。 */
public record JobPositionRequest(
        @NotBlank(message = "岗位名称不能为空") @Size(max = 128) String title,
        @NotBlank(message = "岗位来源不能为空") @Size(max = 128) String source,
        @NotBlank(message = "岗位职责不能为空") @Size(max = 2000) String duties,
        @NotBlank(message = "技能要求不能为空") @Size(max = 2000) String skillRequirements,
        String status) {
}
