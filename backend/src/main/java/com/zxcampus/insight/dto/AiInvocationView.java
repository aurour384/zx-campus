package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.AiInvocation;
import java.time.LocalDateTime;

public record AiInvocationView(
        Long id,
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
        Long adoptedAttemptId,
        String adoptedOutput,
        String confirmedBy,
        LocalDateTime confirmedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static AiInvocationView from(AiInvocation invocation) {
        return new AiInvocationView(
                invocation.id(),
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
                invocation.adoptedAttemptId(),
                invocation.adoptedOutput(),
                invocation.confirmedBy(),
                invocation.confirmedAt(),
                invocation.createdAt(),
                invocation.updatedAt());
    }
}
