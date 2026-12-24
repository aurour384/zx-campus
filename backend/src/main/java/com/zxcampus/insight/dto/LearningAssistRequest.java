package com.zxcampus.insight.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record LearningAssistRequest(
        @NotBlank(message = "不能为空") String studentId,
        @NotBlank(message = "不能为空") String viewerId,
        String positionRef,
        String jobRequirement,
        @NotEmpty(message = "至少选择一项材料") List<String> selectedMaterials,
        String inputText) {
}
