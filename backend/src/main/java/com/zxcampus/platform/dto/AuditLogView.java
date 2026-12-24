package com.zxcampus.platform.dto;

import java.time.OffsetDateTime;

/** 审计日志视图；不包含密码、令牌或文件二进制。 */
public record AuditLogView(
        String auditId,
        String actorAccountId,
        String actorUsername,
        String action,
        String targetType,
        String targetId,
        String result,
        String detail,
        String traceId,
        OffsetDateTime createdAt) {
}
