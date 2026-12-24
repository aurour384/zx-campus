package com.zxcampus.platform.dto;

import java.time.OffsetDateTime;

public record FileReferenceView(
        String referenceId,
        String fileId,
        int versionNo,
        String module,
        String businessType,
        String businessId,
        String boundBy,
        OffsetDateTime boundAt) {
}
