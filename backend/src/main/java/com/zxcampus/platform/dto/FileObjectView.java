package com.zxcampus.platform.dto;

import java.time.OffsetDateTime;

public record FileObjectView(
        String fileId,
        String fileName,
        String contentType,
        long size,
        String purpose,
        int versionNo,
        String classId,
        String uploadedBy,
        OffsetDateTime uploadedAt,
        String status) {
}
