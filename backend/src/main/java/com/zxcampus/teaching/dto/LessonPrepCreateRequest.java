package com.zxcampus.teaching.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

/**
 * 甲06：创建或更新备课包。requiredTypes 为必交清单，空时默认 LESSON_PLAN、SLIDE。
 */
public record LessonPrepCreateRequest(
        @NotBlank String classId,
        @NotBlank String title,
        List<String> requiredTypes) {
}
