package com.zxcampus.teaching.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 甲06：上传一版资料。fileId 可空，表示只有说明没有附件；同名类型每次上传形成新版本。
 */
public record LessonMaterialRequest(
        @NotBlank String materialType,
        @NotBlank String fileName,
        String fileId) {
}
