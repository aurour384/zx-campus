package com.zxcampus.teaching.dto;

import jakarta.validation.constraints.NotBlank;

/** 乙07 · S09：从本人履历选择课程进度或作品作为求职材料；材料归属由服务端校验。 */
public record JobMaterialRequest(
        @NotBlank(message = "materialType 不能为空") String materialType,
        @NotBlank(message = "refId 不能为空") String refId) {
}
