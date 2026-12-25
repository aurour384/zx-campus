package com.zxcampus.academic.dto;

import java.time.LocalDateTime;

public final class AcademicResourceViews {

    private AcademicResourceViews() {
    }

    public record ResourceView(
            String resourceId, String resourceCode, String name, String repoUrl, String status) {
    }

    public record ResourceVersionView(
            String resourceVersionId, String resourceId, int versionNo,
            String checklist, String fileRefIds, String status) {
    }

    public record ResourceDeliveryView(
            String deliveryId, String resourceVersionId, String resourceName, int versionNo,
            String repoUrl, String checklist, String fileRefIds,
            String classId, String teacherId, String courseVersionId, String outlineItemId,
            String status, LocalDateTime deliveredAt) {
    }
}
