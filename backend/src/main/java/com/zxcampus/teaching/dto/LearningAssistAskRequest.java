package com.zxcampus.teaching.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * 3.16 学习与求职辅助（答疑 / 模拟面试 / 简历辅助）的乙侧业务入口请求。
 * 材料只允许本人在「求职材料与岗位」中已选入的条目。
 */
public record LearningAssistAskRequest(
        @NotEmpty(message = "至少选择一项材料") List<@NotBlank(message = "材料编号不能为空") String> materialIds,
        String inputText,
        String positionId,
        String jobRequirement) {
}
