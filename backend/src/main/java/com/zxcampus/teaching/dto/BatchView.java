package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record BatchView(
        String batchId,
        String batchNo,
        String classId,
        String courseVersionId,
        String sessionId,
        String teacherId,
        String title,
        String taskDescription,
        String evaluationCriteria,
        String referenceRepoUrl,
        String referenceMaterial,
        String independentNote,
        String scopeType,
        int receiverCount,
        String status,
        OffsetDateTime publishedAt,
        OffsetDateTime dueAt,
        int version,
        List<Item> items,
        List<Receiver> receivers) {

    public record Item(
            String batchItemId,
            String itemCode,
            String itemName,
            String itemType,
            boolean required,
            int sortNo,
            String remark) {
    }

    public record Receiver(
            String studentId,
            String studentName,
            String classId,
            OffsetDateTime receivedAt,
            OffsetDateTime revokedAt) {
    }
}
