package com.zxcampus.insight.port;

import java.time.LocalDateTime;

public record AiWorkflow(
        Long id,
        String workflowCode,
        String name,
        String purpose,
        String scene,
        AiWorkflowStatus status,
        String verifiedBy,
        LocalDateTime verifiedAt,
        String verifyMessage,
        String publishedBy,
        LocalDateTime publishedAt,
        String disabledBy,
        LocalDateTime disabledAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static AiWorkflow draft(
            String workflowCode, String name, String purpose, String scene, LocalDateTime now) {
        return new AiWorkflow(null, workflowCode, name, purpose, scene, AiWorkflowStatus.DRAFT,
                null, null, null, null, null, null, null, now, now);
    }

    public AiWorkflow withStepsReset(LocalDateTime now) {
        return new AiWorkflow(id, workflowCode, name, purpose, scene, AiWorkflowStatus.DRAFT,
                null, null, null, publishedBy, publishedAt, disabledBy, disabledAt, createdAt, now);
    }

    public AiWorkflow withVerified(boolean success, String newVerifyMessage, String operator, LocalDateTime now) {
        return new AiWorkflow(id, workflowCode, name, purpose, scene,
                success ? AiWorkflowStatus.VERIFIED : AiWorkflowStatus.VERIFY_FAILED,
                operator, now, newVerifyMessage, publishedBy, publishedAt, disabledBy, disabledAt, createdAt, now);
    }

    public AiWorkflow withPublished(String operator, LocalDateTime now) {
        return new AiWorkflow(id, workflowCode, name, purpose, scene, AiWorkflowStatus.PUBLISHED,
                verifiedBy, verifiedAt, verifyMessage, operator, now, disabledBy, disabledAt, createdAt, now);
    }

    public AiWorkflow withDisabled(String operator, LocalDateTime now) {
        return new AiWorkflow(id, workflowCode, name, purpose, scene, AiWorkflowStatus.DISABLED,
                verifiedBy, verifiedAt, verifyMessage, publishedBy, publishedAt, operator, now, createdAt, now);
    }
}
