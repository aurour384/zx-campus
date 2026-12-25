package com.zxcampus.teaching.dto;

import java.util.List;
import java.util.Map;

/**
 * 甲06：备课包详情。送审版、最新版、确认版分别返回：
 * - submittedSnapshot / confirmedSnapshot 为「资料类型 -> 资料编号」快照；
 * - latestSnapshot 为当前每类最新一版；
 * - reviews 带 late 标记，迟到建议不改写确认版。
 */
public record LessonPrepView(
        String id,
        String prepNo,
        String classId,
        String teacherId,
        String title,
        String status,
        List<String> requiredTypes,
        List<MaterialView> materials,
        Map<String, MaterialView> latestSnapshot,
        Map<String, String> submittedSnapshot,
        Map<String, String> confirmedSnapshot,
        List<ReviewView> reviews,
        String submittedAt,
        String confirmedAt,
        String updatedAt) {

    public record MaterialView(
            String id,
            String materialType,
            String typeLabel,
            String fileName,
            String fileId,
            int versionNo,
            String uploadedAt) {
    }

    public record ReviewView(
            String id,
            String reviewType,
            String content,
            boolean late,
            String materialId,
            String createdAt) {
    }
}
