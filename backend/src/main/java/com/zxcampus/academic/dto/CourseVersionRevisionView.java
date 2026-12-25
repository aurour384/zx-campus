package com.zxcampus.academic.dto;

import java.time.LocalDateTime;
import java.util.List;

/** 甲03：从已发布版本生成修订稿的结果，含新版本与目录复制数量。 */
public record CourseVersionRevisionView(
        String courseVersionId,
        String versionCode,
        String name,
        String status,
        String sourceCourseVersionId,
        String sourceVersionCode,
        int copiedItems,
        List<OutlineItemView> items,
        LocalDateTime createdAt) {
}
