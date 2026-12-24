package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.AiInvocation;
import java.time.LocalDateTime;

public record AiInvocationView(
        String id,
        String bizType,
        String bizId,
        String capabilityCode,
        String capabilityVersion,
        String inputVersion,
        String initiatorId,
        String status,
        String resultTarget,
        boolean simulated,
        String errorCode,
        String errorMessage,
        String adoptedAttemptId,
        String adoptedOutput,
        String confirmedBy,
        LocalDateTime confirmedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static AiInvocationView from(AiInvocation invocation) {
        return new AiInvocationView(
                idText(invocation.id()),
                invocation.bizType(),
                invocation.bizId(),
                invocation.capabilityCode(),
                invocation.capabilityVersion(),
                invocation.inputVersion(),
                invocation.initiatorId(),
                invocation.status().name(),
                invocation.resultTarget(),
                invocation.simulated(),
                invocation.errorCode(),
                invocation.errorMessage(),
                idText(invocation.adoptedAttemptId()),
                invocation.adoptedOutput(),
                invocation.confirmedBy(),
                invocation.confirmedAt(),
                invocation.createdAt(),
                invocation.updatedAt());
    }

    /** 编号按字符串传输，避免 JavaScript 安全整数范围问题。 */
    private static String idText(Long id) {
        return id == null ? null : String.valueOf(id);
    }
}
