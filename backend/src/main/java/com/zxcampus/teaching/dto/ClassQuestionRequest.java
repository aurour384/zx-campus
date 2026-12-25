package com.zxcampus.teaching.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 乙06：学生在课中或课后记录疑问。
 * 课程版本与场次可空（课后按知识点记录），班级取当前学生档案，不接收客户端指定班级。
 */
public record ClassQuestionRequest(
        String courseVersionId,
        String sessionId,
        @Size(max = 200) String knowledgePoint,
        @NotBlank(message = "疑问内容不能为空") @Size(max = 2000) String content) {
}
