package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 乙06：疑问与跟进。课程版本与场次随疑问返回，备课入口可据此返回原课。
 * 可见范围由服务端校验：本人、该班负责老师、授权管理者。
 */
public record ClassQuestionView(
        String questionId,
        String classId,
        String className,
        String courseVersionId,
        String sessionId,
        String knowledgePoint,
        String studentId,
        String studentName,
        String content,
        String status,
        OffsetDateTime createdAt,
        List<QuestionFollowupView> followups) {
}
