package com.zxcampus.academic.dto;

import java.util.List;

/** 甲07：课程草案生成结果，带 AI 调用追溯编号与模拟标记。 */
public record CourseDraftView(
        String courseVersionId,
        String versionCode,
        String invocationId,
        String taskId,
        boolean simulated,
        int unreviewedCount,
        List<OutlineItemView> outlineItems) {
}
