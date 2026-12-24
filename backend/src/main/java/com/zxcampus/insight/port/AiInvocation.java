package com.zxcampus.insight.port;

import java.time.LocalDateTime;

public record AiInvocation(
        Long id,
        String bizType,
        String bizId,
        String capabilityCode,
        String capabilityVersion,
        String inputVersion,
        String initiatorId,
        AiInvocationStatus status,
        String resultTarget,
        String inputPayload,
        String errorCode,
        String errorMessage,
        boolean simulated,
        Long adoptedAttemptId,
        String adoptedOutput,
        String confirmedBy,
        LocalDateTime confirmedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static AiInvocation pending(
            String bizType,
            String bizId,
            String capabilityCode,
            String capabilityVersion,
            String inputVersion,
            String initiatorId,
            String resultTarget,
            String inputPayload,
            LocalDateTime now) {
        return new AiInvocation(
                null, bizType, bizId, capabilityCode, capabilityVersion, inputVersion, initiatorId,
                AiInvocationStatus.PENDING, resultTarget, inputPayload, null, null, false,
                null, null, null, null, now, now);
    }

    public AiInvocation withProcessing(LocalDateTime now) {
        return new AiInvocation(
                id, bizType, bizId, capabilityCode, capabilityVersion, inputVersion, initiatorId,
                AiInvocationStatus.PROCESSING, resultTarget, inputPayload, errorCode, errorMessage, simulated,
                adoptedAttemptId, adoptedOutput, confirmedBy, confirmedAt, createdAt, now);
    }

    public AiInvocation withAttemptResult(
            AiInvocationStatus newStatus, String newErrorCode, String newErrorMessage,
            boolean newSimulated, LocalDateTime now) {
        return new AiInvocation(
                id, bizType, bizId, capabilityCode, capabilityVersion, inputVersion, initiatorId,
                newStatus, resultTarget, inputPayload, newErrorCode, newErrorMessage, newSimulated,
                adoptedAttemptId, adoptedOutput, confirmedBy, confirmedAt, createdAt, now);
    }

    public AiInvocation withConfirmation(
            Long newAdoptedAttemptId, String newAdoptedOutput, String newConfirmedBy, LocalDateTime now) {
        return new AiInvocation(
                id, bizType, bizId, capabilityCode, capabilityVersion, inputVersion, initiatorId,
                AiInvocationStatus.MANUAL_HANDLED, resultTarget, inputPayload, errorCode, errorMessage, simulated,
                newAdoptedAttemptId, newAdoptedOutput, newConfirmedBy, now, createdAt, now);
    }
}
